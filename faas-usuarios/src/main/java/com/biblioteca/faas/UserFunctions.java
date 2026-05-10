package com.biblioteca.faas;

import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
import com.biblioteca.faas.dto.UserDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.*;
import java.util.Optional;

public class UserFunctions {

    private final ObjectMapper mapper = new ObjectMapper();

    @FunctionName("CreateUser")
    public HttpResponseMessage createUser(
            @HttpTrigger(name = "req", methods = {HttpMethod.POST}, route = "usuarios", authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {
        
        context.getLogger().info("Processing CreateUser request.");
        String body = request.getBody().orElse(null);

        if (body == null) {
            return request.createResponseBuilder(HttpStatus.BAD_REQUEST).body("Request body cannot be empty").build();
        }

        try {
            UserDTO userDto = mapper.readValue(body, UserDTO.class);
            if (userDto.getNombre() == null || userDto.getCorreo() == null) {
                return request.createResponseBuilder(HttpStatus.BAD_REQUEST).body("Nombre and correo are required").build();
            }

            String dbUrl = System.getenv("DB_URL");
            String user = System.getenv("DB_USER");
            String pass = System.getenv("DB_PASSWORD");

            try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
                String insertSql = "INSERT INTO USUARIOS (NOMBRE, CORREO) VALUES (?, ?)";
                try (PreparedStatement st = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    st.setString(1, userDto.getNombre());
                    st.setString(2, userDto.getCorreo());
                    st.executeUpdate();
                    
                    try (ResultSet generatedKeys = st.getGeneratedKeys()) {
                        if (generatedKeys.next()) {
                            userDto.setIdUsuario(generatedKeys.getLong(1));
                        }
                    }
                }
                return request.createResponseBuilder(HttpStatus.CREATED)
                        .header("Content-Type", "application/json")
                        .body(mapper.writeValueAsString(userDto))
                        .build();
            }

        } catch (Exception e) {
            context.getLogger().severe("Error: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error parsing request or database error: " + e.getMessage())
                    .build();
        }
    }

    @FunctionName("GetUser")
    public HttpResponseMessage getUser(
            @HttpTrigger(name = "req", methods = {HttpMethod.GET}, route = "usuarios/{id}", authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            @BindingName("id") Long id,
            final ExecutionContext context) {
        
        context.getLogger().info("Processing GetUser request for ID: " + id);

        String dbUrl = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String pass = System.getenv("DB_PASSWORD");

        try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
            String q = "SELECT ID_USUARIO, NOMBRE, CORREO FROM USUARIOS WHERE ID_USUARIO = ?";
            try (PreparedStatement st = conn.prepareStatement(q)) {
                st.setLong(1, id);
                try (ResultSet rs = st.executeQuery()) {
                    if (rs.next()) {
                        UserDTO userDto = new UserDTO(rs.getLong("ID_USUARIO"), rs.getString("NOMBRE"), rs.getString("CORREO"));
                        return request.createResponseBuilder(HttpStatus.OK)
                                .header("Content-Type", "application/json")
                                .body(mapper.writeValueAsString(userDto))
                                .build();
                    } else {
                        return request.createResponseBuilder(HttpStatus.NOT_FOUND).body("User not found").build();
                    }
                }
            }
        } catch (Exception e) {
            context.getLogger().severe("Error: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Database error: " + e.getMessage())
                    .build();
        }
    }

    @FunctionName("EliminarUsuario")
    public HttpResponseMessage eliminarUsuario(
            @HttpTrigger(name = "req", methods = {HttpMethod.DELETE}, route = "usuarios/{id}", authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            @BindingName("id") Long id,
            final ExecutionContext context) {
        
        context.getLogger().info("Processing EliminarUsuario request for ID: " + id);

        String dbUrl = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String pass = System.getenv("DB_PASSWORD");

        try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
            // 1. Disparar evento de limpieza de prestamos (Simulado)
            try {
                String cleanupEndpoint = System.getenv("EVENT_GRID_CLEANUP_ENDPOINT");
                if (cleanupEndpoint != null && !cleanupEndpoint.isEmpty()) {
                    String eventData = String.format("[{\"id\": \"1\", \"eventType\": \"Biblioteca.Usuario\", \"subject\": \"UsuarioEliminado\", \"eventTime\": \"2024-01-01T00:00:00Z\", \"data\": {\"idUsuario\": %d}, \"dataVersion\": \"1.0\"}]", id);
                    
                    java.net.http.HttpClient httpClient = java.net.http.HttpClient.newHttpClient();
                    java.net.http.HttpRequest httpRequest = java.net.http.HttpRequest.newBuilder()
                            .uri(java.net.URI.create(cleanupEndpoint))
                            .header("Content-Type", "application/json")
                            .header("aeg-event-type", "Notification")
                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString(eventData))
                            .build();
                    
                    httpClient.send(httpRequest, java.net.http.HttpResponse.BodyHandlers.ofString());
                    context.getLogger().info("Evento de Limpieza de Prestamos publicado exitosamente a " + cleanupEndpoint);
                }
            } catch (Exception e) {
                context.getLogger().warning("Error al notificar limpieza de prestamos: " + e.getMessage());
            }

            // 2. Eliminar el usuario
            String deleteSql = "DELETE FROM USUARIOS WHERE ID_USUARIO = ?";
            try (PreparedStatement st = conn.prepareStatement(deleteSql)) {
                st.setLong(1, id);
                int rows = st.executeUpdate();
                if (rows > 0) {
                    return request.createResponseBuilder(HttpStatus.OK).body("Usuario eliminado correctamente").build();
                } else {
                    return request.createResponseBuilder(HttpStatus.NOT_FOUND).body("Usuario no encontrado").build();
                }
            }
        } catch (Exception e) {
            context.getLogger().severe("Error: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Database error: " + e.getMessage())
                    .build();
        }
    }
}
