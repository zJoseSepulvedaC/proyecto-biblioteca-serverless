# Sistema de Biblioteca Serverless

Proyecto universitario de la materia Desarrollo Cloud Native. Implementa un sistema de préstamos de libros usando arquitectura serverless con Java, Spring Boot y Azure Functions.

## Estructura del proyecto

```
/
├── db/                  Script SQL de inicialización para Oracle XE
├── bff-service/         API REST en Spring Boot (orquestador)
├── faas-prestamos/      Función serverless en Java (Azure Functions)
└── docker-compose.yml   Levanta los tres servicios de forma local
```

## Cómo funciona

El cliente hace un POST al BFF. El BFF reenvía la request a la función serverless. La función se conecta a Oracle, verifica que el libro esté disponible, registra el préstamo y actualiza el estado del libro.

```
Cliente → BFF (Spring Boot :9080) → FaaS (Azure Function :9081) → Oracle XE (:1522)
```

## Prerequisitos

- Docker Desktop corriendo

## Levantar el proyecto

```bash
docker-compose up -d --build
```

La primera vez tarda un par de minutos porque Oracle necesita inicializar la base de datos y correr el script. Una vez que está listo, se puede probar.

## Probar el endpoint

```bash
curl -X POST http://localhost:9080/api/biblioteca/solicitar \
  -H "Content-Type: application/json" \
  -d '{"idLibro": 1, "idUsuario": 1}'
```

Respuesta esperada: `Prestamo exitoso`

Si el libro ya fue prestado, retorna un 409 indicando que no está disponible.

## Base de datos

Las tablas que se crean son `USUARIOS`, `LIBROS` y `PRESTAMOS`. El script de inicialización carga un par de libros y un usuario de prueba para poder testear directo.

## Tecnologías

- Java 17
- Spring Boot 3.2
- Azure Functions Java SDK 3.0
- Oracle XE 21c (imagen gvenzl/oracle-xe)
- Docker Compose
