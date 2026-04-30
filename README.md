# Proyecto Biblioteca - Arquitectura Cloud Native (FaaS & Event-Driven)

Este repositorio contiene el sistema de biblioteca evolucionado utilizando una arquitectura orientada a eventos (Event-Driven) y Serverless (Functions as a Service). El proyecto ha sido completamente "containerizado" para ejecutarse de forma local mediante Docker, simulando los servicios en la nube de Azure (como Event Grid y Azure Functions).

## 🚀 Arquitectura del Proyecto

El proyecto está compuesto por los siguientes servicios principales (todos orquestados con `docker-compose`):

1. **Oracle DB (`oracle-db`)**: Base de datos relacional Oracle XE inicializada automáticamente.
2. **FaaS Préstamos (`faas-service` - Puerto 9081)**: Función encargada de registrar los préstamos y publicarlos como eventos (Event Grid / Webhook Local). Adicionalmente sirve GraphQL.
3. **FaaS Auditoría (`faas-auditoria` - Puerto 9083)**: Función con un `EventGridTrigger` (simulado localmente) que escucha los préstamos realizados y escribe en los logs de auditoría.
4. **FaaS Usuarios (`faas-usuarios` - Puerto 9082)**: Gestión de los usuarios del sistema.
5. **BFF Service (`bff-service` - Puerto 9080)**: *Backend For Frontend* que unifica y consume los servicios expuestos por las distintas FaaS.

---

## 🛠️ Requisitos Previos

* **Docker Desktop** (con soporte para contenedores Linux).
* **Git** (para clonar el repositorio).
* **Postman** (opcional, para realizar las pruebas de los endpoints).

---

## ⚙️ Cómo Ejecutar el Proyecto (Paso a Paso)

1. Abre una terminal en la raíz del proyecto (donde se encuentra el archivo `docker-compose.yml`).
2. Ejecuta el siguiente comando para construir y levantar todos los servicios:

```bash
docker-compose up --build
```

3. Espera a que los contenedores arranquen. Podrás visualizar en tu Docker Desktop (o en los logs de la consola) que los siguientes contenedores están en verde:
   - `oracle-db-biblioteca`
   - `faas-service-biblioteca`
   - `faas-usuarios-biblioteca`
   - `faas-auditoria-biblioteca`
   - `bff-service-biblioteca`

*(Nota: La base de datos Oracle puede tardar unos 1-2 minutos en estar completamente disponible la primera vez que inicia).*

---

## 🧪 Pruebas con Postman (Endpoints Principales)

Una vez que los servicios estén corriendo correctamente, puedes usar Postman o `curl` para interactuar con los siguientes endpoints:

### 1. Registrar un Préstamo (FaaS Préstamos)
Este endpoint evalúa la disponibilidad del libro, crea el registro en la BD y **dispara automáticamente el evento** a la función de auditoría de forma asíncrona.

- **URL**: `http://localhost:9081/api/RegistrarPrestamo`
- **Método**: `POST`
- **Headers**: `Content-Type: application/json`
- **Body** (JSON):
```json
{
  "idLibro": 1,
  "idUsuario": 1
}
```
**Resultado Esperado:** 
Recibirás un código `200 OK` con el mensaje `Prestamo exitoso`. 
Si observas la consola de Docker para el contenedor **`faas-auditoria-biblioteca`**, verás el log: 
`[INFO] Evento recibido: Prestamo registrado para el libro 1 por el usuario 1`.

---

### 2. Consultar Usuarios (FaaS Usuarios)
Obtén la lista de usuarios desde el FaaS dedicado.

- **URL**: `http://localhost:9082/api/usuarios`
- **Método**: `GET`

---

### 3. Consultar GraphQL (FaaS Service)
Si tu aplicación expone la capa de datos vía GraphQL.

- **URL**: `http://localhost:9081/api/graphql`
- **Método**: `POST`
- **Headers**: `Content-Type: application/json`
- **Body** (JSON) - *Ejemplo de consulta*:
```json
{
  "query": "{ libros { id titulo disponible } }"
}
```

---

## 🛑 Detener el Proyecto

Para detener todos los servicios y eliminar la red local (manteniendo el estado de la base de datos si usaste volúmenes externos), puedes ejecutar:

```bash
docker-compose down
```
