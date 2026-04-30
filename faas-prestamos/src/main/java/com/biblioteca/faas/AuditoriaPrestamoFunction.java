package com.biblioteca.faas;

import com.microsoft.azure.functions.annotation.*;
import com.microsoft.azure.functions.*;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.databind.ObjectMapper;

public class AuditoriaPrestamoFunction {

    @FunctionName("AuditoriaPrestamo")
    public HttpResponseMessage run(
        @HttpTrigger(name = "req", methods = {HttpMethod.POST}, authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
        final ExecutionContext context) {
        
        String event = request.getBody().orElse("");
        try {
            ObjectMapper mapper = new ObjectMapper();
            List<Map<String, Object>> eventList = mapper.readValue(event, List.class);
            
            if (!eventList.isEmpty()) {
                Map<String, Object> eventData = eventList.get(0);
                Map<String, Object> data = (Map<String, Object>) eventData.get("data");
                
                if (data != null) {
                    Object idLibro = data.get("idLibro");
                    Object idUsuario = data.get("idUsuario");
                    
                    System.out.println("[AUDITORIA] Evento recibido: Prestamo registrado para el libro " + idLibro + " por el usuario " + idUsuario);
                } else {
                    System.out.println("[AUDITORIA] Evento recibido pero no contiene datos: " + event);
                }
            }
        } catch (Exception e) {
            System.out.println("[AUDITORIA] Error al procesar el evento: " + e.getMessage());
            System.out.println("[AUDITORIA] Evento recibido (Raw): " + event);
        }
        
        return request.createResponseBuilder(HttpStatus.OK).body("Auditoria procesada").build();
    }
}
