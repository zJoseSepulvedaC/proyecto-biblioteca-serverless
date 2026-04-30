package com.biblioteca.bff.controller;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.*;

@RestController
@RequestMapping("/api/biblioteca")
public class BibliotecaController {

    private final RestTemplate restTemplate = new RestTemplate();

    @PostMapping("/usuarios")
    public ResponseEntity<String> createUser(@RequestBody String jsonBody) {
        String faasUsuariosUrl = System.getenv("FAAS_USUARIOS_URL");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<String> entity = new HttpEntity<>(jsonBody, headers);

        try {
            return restTemplate.postForEntity(faasUsuariosUrl, entity, String.class);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error en BFF: " + e.getMessage());
        }
    }

    @PostMapping("/solicitar")
    public ResponseEntity<String> solicitarPrestamo(@RequestBody String jsonBody) {
        String faasPrestamosUrl = System.getenv("FAAS_PRESTAMOS_URL");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<String> entity = new HttpEntity<>(jsonBody, headers);

        try {
            return restTemplate.postForEntity(faasPrestamosUrl, entity, String.class);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error en BFF: " + e.getMessage());
        }
    }

    @GetMapping("/usuarios/{id}")
    public ResponseEntity<String> getUser(@PathVariable("id") Long id) {
        String faasUsuariosUrl = System.getenv("FAAS_USUARIOS_URL");

        try {
            return restTemplate.getForEntity(faasUsuariosUrl + "/" + id, String.class);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error en BFF: " + e.getMessage());
        }
    }

    @PostMapping("/graphql")
    public ResponseEntity<String> graphql(@RequestBody String jsonBody) {
        String faasGraphqlUrl = System.getenv("FAAS_GRAPHQL_URL");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<String> entity = new HttpEntity<>(jsonBody, headers);

        try {
            return restTemplate.postForEntity(faasGraphqlUrl, entity, String.class);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error en BFF: " + e.getMessage());
        }
    }
}