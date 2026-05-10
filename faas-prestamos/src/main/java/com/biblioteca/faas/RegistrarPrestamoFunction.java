package com.biblioteca.faas;

import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
import com.azure.messaging.eventgrid.*;
import com.azure.core.credential.AzureKeyCredential;
import com.azure.core.util.BinaryData;
import java.sql.*;
import java.util.Optional;

public class RegistrarPrestamoFunction {

    @FunctionName("RegistrarPrestamo")
    public HttpResponseMessage run(
            @HttpTrigger(name = "req", methods = {
                    HttpMethod.POST }, authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<PrestamoRequest>> request,
            final ExecutionContext context) {

        context.getLogger().info("Iniciando procesamiento de prestamo en Oracle...");

        // Obtener el cuerpo de la peticion
        PrestamoRequest body = request.getBody().orElse(null);

        // Validacion de entrada
        if (body == null || body.idLibro == 0 || body.idUsuario == 0) {
            return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                    .body("JSON invalido. Use campos: idLibro e idUsuario")
                    .build();
        }

        // Datos de conexion desde variables de entorno
        String dbUrl = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String pass = System.getenv("DB_PASSWORD");

        try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
            conn.setAutoCommit(false); // Iniciar transaccion

            // 1. Validar disponibilidad usando el esquema por defecto
            String checkSql = "SELECT DISPONIBLE FROM LIBROS WHERE ID_LIBRO = ? FOR UPDATE";
            try (PreparedStatement st = conn.prepareStatement(checkSql)) {
                st.setInt(1, body.idLibro);
                try (ResultSet rs = st.executeQuery()) {

                    if (rs.next() && rs.getInt("DISPONIBLE") == 1) {

                        // 2. Registrar el Prestamo en PRESTAMOS
                        String insertSql = "INSERT INTO PRESTAMOS (ID_LIBRO, ID_USUARIO) VALUES (?, ?)";
                        try (PreparedStatement ins = conn.prepareStatement(insertSql)) {
                            ins.setInt(1, body.idLibro);
                            ins.setInt(2, body.idUsuario);
                            ins.executeUpdate();
                        }

                        // 3. (Comentado) Actualizar libro a no disponible en LIBROS - Ahora se hace via Evento
                        /*
                        String updateSql = "UPDATE LIBROS SET DISPONIBLE = 0 WHERE ID_LIBRO = ?";
                        try (PreparedStatement upd = conn.prepareStatement(updateSql)) {
                            upd.setInt(1, body.idLibro);
                            upd.executeUpdate();
                        }
                        */

                        conn.commit(); // Confirmar cambios
                        System.out.println("[EVENTO DISPARADO] Enviando a ActualizarStock y Auditoría...");

                        // 4. Publicar evento para Actualizar Stock
                        try {
                            String stockEndpoint = System.getenv("EVENT_GRID_STOCK_ENDPOINT");
                            if (stockEndpoint != null && !stockEndpoint.isEmpty()) {
                                String eventData = String.format("[{\"id\": \"1\", \"eventType\": \"Biblioteca.Stock\", \"subject\": \"ActualizarStock\", \"eventTime\": \"2024-01-01T00:00:00Z\", \"data\": {\"idLibro\": %d, \"operacion\": \"restar\"}, \"dataVersion\": \"1.0\"}]", body.idLibro);
                                
                                java.net.http.HttpClient httpClient = java.net.http.HttpClient.newHttpClient();
                                java.net.http.HttpRequest httpRequest = java.net.http.HttpRequest.newBuilder()
                                        .uri(java.net.URI.create(stockEndpoint))
                                        .header("Content-Type", "application/json")
                                        .header("aeg-event-type", "Notification")
                                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(eventData))
                                        .build();
                                
                                httpClient.send(httpRequest, java.net.http.HttpResponse.BodyHandlers.ofString());
                                context.getLogger().info("Evento de Stock publicado exitosamente a " + stockEndpoint);
                            }
                        } catch (Exception e) {
                            context.getLogger().warning("Error al notificar stock: " + e.getMessage());
                        }

                        // 5. Publicar evento en Event Grid (Auditoria)
                        try {
                            String endpoint = System.getenv("EVENT_GRID_ENDPOINT");
                            String key = System.getenv("EVENT_GRID_KEY");
                            
                            if (endpoint != null && !endpoint.isEmpty() && key != null && !key.isEmpty() && !endpoint.equals("<YOUR_EVENT_GRID_ENDPOINT>")) {
                                if (endpoint.startsWith("http://")) {
                                    // Simulador de Eventos para red Docker
                                    String eventData = String.format("[{\"id\": \"1\", \"eventType\": \"Biblioteca.Prestamo\", \"subject\": \"PrestamoRegistrado\", \"eventTime\": \"2024-01-01T00:00:00Z\", \"data\": {\"idLibro\": %d, \"idUsuario\": %d}, \"dataVersion\": \"1.0\"}]", body.idLibro, body.idUsuario);
                                    
                                    java.net.http.HttpClient httpClient = java.net.http.HttpClient.newHttpClient();
                                    java.net.http.HttpRequest httpRequest = java.net.http.HttpRequest.newBuilder()
                                            .uri(java.net.URI.create(endpoint))
                                            .header("Content-Type", "application/json")
                                            .header("aeg-event-type", "Notification")
                                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString(eventData))
                                            .build();
                                    
                                    httpClient.send(httpRequest, java.net.http.HttpResponse.BodyHandlers.ofString());
                                    context.getLogger().info("Evento publicado (Simulador HTTP) exitosamente a " + endpoint);
                                } else {
                                    EventGridPublisherClient<EventGridEvent> client = new EventGridPublisherClientBuilder()
                                            .endpoint(endpoint)
                                            .credential(new AzureKeyCredential(key))
                                            .buildEventGridEventPublisherClient();

                                    String eventData = String.format("{\"idLibro\": %d, \"idUsuario\": %d}", body.idLibro, body.idUsuario);
                                    EventGridEvent event = new EventGridEvent(
                                            "PrestamoRegistrado",
                                            "Biblioteca.Prestamo",
                                            BinaryData.fromString(eventData),
                                            "1.0");

                                    client.sendEvent(event);
                                    context.getLogger().info("Evento publicado en Event Grid exitosamente.");
                                }
                            }
                        } catch (Exception egEx) {
                            context.getLogger().warning("No se pudo publicar en Event Grid: " + egEx.getMessage());
                        }

                        return request.createResponseBuilder(HttpStatus.OK)
                                .body("Prestamo exitoso")
                                .build();
                    } else {
                        conn.rollback();
                        return request.createResponseBuilder(HttpStatus.CONFLICT)
                                .body("Libro no disponible o no existe")
                                .build();
                    }
                }
            }
        } catch (Exception e) {
            context.getLogger().severe("Error de BD: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error DB: " + e.getMessage())
                    .build();
        }
    }

    // Clase DTO estatica para el mapeo de Jackson
    public static class PrestamoRequest {
        public int idLibro;
        public int idUsuario;

        public PrestamoRequest() {
        } // Constructor necesario
    }
}