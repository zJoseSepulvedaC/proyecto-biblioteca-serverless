package com.biblioteca.faas;

import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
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

                        // 3. Actualizar libro a no disponible en LIBROS
                        String updateSql = "UPDATE LIBROS SET DISPONIBLE = 0 WHERE ID_LIBRO = ?";
                        try (PreparedStatement upd = conn.prepareStatement(updateSql)) {
                            upd.setInt(1, body.idLibro);
                            upd.executeUpdate();
                        }

                        conn.commit(); // Confirmar cambios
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