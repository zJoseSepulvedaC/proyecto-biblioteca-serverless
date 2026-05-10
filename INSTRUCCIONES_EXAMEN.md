# Instrucciones del Examen - Sistema de Biblioteca Serverless

Este documento detalla la arquitectura, el flujo de eventos y las instrucciones para desplegar y probar el sistema de biblioteca actualizado con lógica de stock y cascada de eliminación.

## 1. Arquitectura del Sistema

El sistema sigue un patrón **BFF -> FaaS -> Eventos**, diseñado para ser escalable y desacoplado.

- **BFF (Backend for Frontend)**: Actúa como punto de entrada único, abstrayendo la complejidad de las funciones serverless al cliente final.
- **FaaS (Function as a Service)**: Lógica de negocio dividida en micro-funciones autónomas (Usuarios, Préstamos, Auditoría, Stock).
- **Eventos (Event-Driven)**: Utiliza un simulador de **Azure Event Grid** dentro de la red Docker para la comunicación asíncrona entre funciones.

### Diagrama de Componentes

```mermaid
graph TD
    Client[Cliente / Frontend] -->|REST/GraphQL| BFF[BFF Service]
    
    BFF -->|POST /usuarios| FU_Create[FaaS CreateUser]
    BFF -->|DELETE /usuarios/:id| FU_Delete[FaaS EliminarUsuario]
    BFF -->|POST /prestamos| FS_Reg[FaaS RegistrarPrestamo]
    
    FU_Delete -.->|Evento: UsuarioEliminado| FS_Clean[FaaS LimpiarPrestamos]
    FS_Reg -.->|Evento: PrestamoRegistrado| FS_Stock[FaaS ActualizarStock]
    FS_Reg -.->|Evento: PrestamoRegistrado| FA_Audit[FaaS Auditoria]
    
    subgraph "Base de Datos"
        DB[(Oracle DB)]
    end
    
    FU_Create --> DB
    FU_Delete --> DB
    FS_Reg --> DB
    FS_Stock --> DB
    FS_Clean --> DB
```

## 2. Requisitos Implementados

### 2.a.1 Lógica de Stock (Evento)
Cuando se registra un préstamo en `RegistrarPrestamoFunction`, ya no se actualiza el stock directamente en la misma transacción. En su lugar:
1. Se inserta el registro en la tabla `PRESTAMOS`.
2. Se dispara un evento `Biblioteca.Stock` con el `idLibro`.
3. La nueva función `ActualizarStockFunction` recibe el evento y resta 1 a la columna `DISPONIBLE` de la tabla `LIBROS`.

### 2.a.2 Lógica de Cascada (Evento)
Al eliminar un usuario mediante `EliminarUsuarioFunction` (Trigger HTTP DELETE):
1. Se dispara un evento `Biblioteca.Usuario` hacia la función `LimpiarPrestamosFunction`.
2. `LimpiarPrestamosFunction` elimina todos los registros de la tabla `PRESTAMOS` asociados a ese `idUsuario`.
3. Posteriormente, la función original procede a eliminar el registro del usuario en la tabla `USUARIOS`.

## 3. Comandos de Despliegue y Pruebas

### Despliegue con Docker
Para levantar todo el ecosistema (Oracle DB, FaaS, BFF):

```powershell
# Construir y levantar contenedores
docker-compose up --build -d

# Ver logs de las funciones (para ver los eventos)
docker logs -f faas-service-biblioteca
```

### Verificación en Base de Datos
Para entrar a la consola de Oracle y verificar los datos:

```powershell
docker exec -it oracle-db-biblioteca sqlplus biblioteca/biblioteca@XEPDB1
```

Consultas útiles:
```sql
SELECT * FROM LIBROS;
SELECT * FROM PRESTAMOS;
SELECT * FROM USUARIOS;
```

## 4. Estructura de Entrega

El proyecto está organizado para ser entregado en un archivo `.zip` con la siguiente estructura:
- `/bff-service`: Código fuente del Backend-for-Frontend.
- `/faas-prestamos`: Proyecto Java con las funciones de Préstamos, Stock, Auditoría y Limpieza.
- `/faas-usuarios`: Proyecto Java con las funciones de Gestión de Usuarios.
- `/db`: Scripts SQL de inicialización (`init.sql`).
- `docker-compose.yml`: Orquestación de servicios.
- `INSTRUCCIONES_EXAMEN.md`: Este archivo de documentación.
