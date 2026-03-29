package com.biblioteca.bff.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.*;

@RestController
@RequestMapping("/api/biblioteca")
public class BibliotecaController {

    private final RestTemplate restTemplate = new RestTemplate();

    @PostMapping("/solicitar")
    public ResponseEntity<String> solicitar(@RequestBody String jsonBody) {
        String faasUrl = System.getenv("FAAS_URL");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<String> entity = new HttpEntity<>(jsonBody, headers);

        try {
            // Enviamos el JSON tal cual llega desde Postman
            return restTemplate.postForEntity(faasUrl, entity, String.class);
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Error en BFF: " + e.getMessage());
        }
    }
}