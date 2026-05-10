package com.biblioteca.faas;

import com.microsoft.azure.functions.annotation.*;
import com.microsoft.azure.functions.*;
import java.sql.*;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.databind.ObjectMapper;

public class ActualizarStockFunction {

    @FunctionName("ActualizarStock")
    public HttpResponseMessage run(
            @HttpTrigger(name = "req", methods = {HttpMethod.POST}, authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {
        
        context.getLogger().info("Evento de Actualizacion de Stock recibido.");
        String event = request.getBody().orElse("");
        
        try {
            ObjectMapper mapper = new ObjectMapper();
            List<Map<String, Object>> eventList = mapper.readValue(event, List.class);
            
            if (!eventList.isEmpty()) {
                Map<String, Object> eventData = eventList.get(0);
                Map<String, Object> data = (Map<String, Object>) eventData.get("data");
                
                if (data != null) {
                    int idLibro = ((Number) data.get("idLibro")).intValue();
                    String operacion = (String) data.get("operacion");
                    
                    String dbUrl = System.getenv("DB_URL");
                    String user = System.getenv("DB_USER");
                    String pass = System.getenv("DB_PASSWORD");
                    
                    try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
                        String sql = "";
                        if ("restar".equals(operacion)) {
                            sql = "UPDATE LIBROS SET DISPONIBLE = DISPONIBLE - 1 WHERE ID_LIBRO = ?";
                        } else if ("sumar".equals(operacion)) {
                            sql = "UPDATE LIBROS SET DISPONIBLE = DISPONIBLE + 1 WHERE ID_LIBRO = ?";
                        }
                        
                        if (!sql.isEmpty()) {
                            try (PreparedStatement st = conn.prepareStatement(sql)) {
                                st.setInt(1, idLibro);
                                int rows = st.executeUpdate();
                                context.getLogger().info("Stock actualizado para libro " + idLibro + ". Filas afectadas: " + rows);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            context.getLogger().severe("Error al actualizar stock: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage()).build();
        }
        
        return request.createResponseBuilder(HttpStatus.OK).body("Stock procesado").build();
    }
}
