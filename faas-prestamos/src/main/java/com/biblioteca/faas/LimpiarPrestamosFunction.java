package com.biblioteca.faas;

import com.microsoft.azure.functions.annotation.*;
import com.microsoft.azure.functions.*;
import java.sql.*;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.databind.ObjectMapper;

public class LimpiarPrestamosFunction {

    @FunctionName("LimpiarPrestamos")
    public HttpResponseMessage run(
            @HttpTrigger(name = "req", methods = {HttpMethod.POST}, authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {
        
        context.getLogger().info("Evento de Limpieza de Prestamos recibido.");
        String event = request.getBody().orElse("");
        
        try {
            ObjectMapper mapper = new ObjectMapper();
            List<Map<String, Object>> eventList = mapper.readValue(event, List.class);
            
            if (!eventList.isEmpty()) {
                Map<String, Object> eventData = eventList.get(0);
                Map<String, Object> data = (Map<String, Object>) eventData.get("data");
                
                if (data != null) {
                    int idUsuario = ((Number) data.get("idUsuario")).intValue();
                    
                    String dbUrl = System.getenv("DB_URL");
                    String user = System.getenv("DB_USER");
                    String pass = System.getenv("DB_PASSWORD");
                    
                    try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
                        String sql = "DELETE FROM PRESTAMOS WHERE ID_USUARIO = ?";
                        try (PreparedStatement st = conn.prepareStatement(sql)) {
                            st.setInt(1, idUsuario);
                            int rows = st.executeUpdate();
                            context.getLogger().info("Prestamos eliminados para el usuario " + idUsuario + ". Filas afectadas: " + rows);
                        }
                    }
                }
            }
        } catch (Exception e) {
            context.getLogger().severe("Error al limpiar prestamos: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage()).build();
        }
        
        return request.createResponseBuilder(HttpStatus.OK).body("Limpieza procesada").build();
    }
}
