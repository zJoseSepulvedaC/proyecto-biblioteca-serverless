package com.biblioteca.faas;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
import graphql.ExecutionInput;
import graphql.ExecutionResult;
import graphql.GraphQL;
import graphql.schema.DataFetcher;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class GraphQLFunction {

    private static GraphQL graphQL;
    private static final ObjectMapper mapper = new ObjectMapper();

    static {
        try {
            InputStream is = GraphQLFunction.class.getClassLoader().getResourceAsStream("schema.graphqls");
            if(is == null) {
                System.err.println("schema.graphqls not found");
            } else {
                Reader reader = new InputStreamReader(is);
                TypeDefinitionRegistry typeRegistry = new SchemaParser().parse(reader);
                RuntimeWiring wiring = buildRuntimeWiring();
                GraphQLSchema schema = new SchemaGenerator().makeExecutableSchema(typeRegistry, wiring);
                graphQL = GraphQL.newGraphQL(schema).build();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static RuntimeWiring buildRuntimeWiring() {
        return RuntimeWiring.newRuntimeWiring()
                .type("Query", typeWiring -> typeWiring.dataFetcher("listarPrestamos", listarPrestamosFetcher()))
                .type("Mutation", typeWiring -> typeWiring.dataFetcher("registrarPrestamo", registrarPrestamoFetcher()))
                .build();
    }

    private static DataFetcher<List<Map<String, Object>>> listarPrestamosFetcher() {
        return dataFetchingEnvironment -> {
            List<Map<String, Object>> prestamos = new ArrayList<>();
            String dbUrl = System.getenv("DB_URL");
            String user = System.getenv("DB_USER");
            String pass = System.getenv("DB_PASSWORD");

            try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
                String sql = "SELECT p.ID_PRESTAMO, p.FECHA_PRESTAMO, " +
                             "u.ID_USUARIO, u.NOMBRE, u.CORREO, " +
                             "l.ID_LIBRO, l.TITULO, l.AUTOR " +
                             "FROM PRESTAMOS p " +
                             "JOIN USUARIOS u ON p.ID_USUARIO = u.ID_USUARIO " +
                             "JOIN LIBROS l ON p.ID_LIBRO = l.ID_LIBRO";
                try (PreparedStatement st = conn.prepareStatement(sql);
                     ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> prestamo = new HashMap<>();
                        prestamo.put("idPrestamo", rs.getInt("ID_PRESTAMO"));
                        prestamo.put("fechaPrestamo", rs.getString("FECHA_PRESTAMO"));

                        Map<String, Object> usuario = new HashMap<>();
                        usuario.put("idUsuario", rs.getInt("ID_USUARIO"));
                        usuario.put("nombre", rs.getString("NOMBRE"));
                        usuario.put("correo", rs.getString("CORREO"));
                        prestamo.put("usuario", usuario);

                        Map<String, Object> libro = new HashMap<>();
                        libro.put("idLibro", rs.getInt("ID_LIBRO"));
                        libro.put("titulo", rs.getString("TITULO"));
                        libro.put("autor", rs.getString("AUTOR"));
                        prestamo.put("libro", libro);

                        prestamos.add(prestamo);
                    }
                }
            } catch(Exception e) {
                e.printStackTrace();
            }
            return prestamos;
        };
    }

    private static DataFetcher<String> registrarPrestamoFetcher() {
        return dataFetchingEnvironment -> {
            Integer idLibro = dataFetchingEnvironment.getArgument("idLibro");
            Integer idUsuario = dataFetchingEnvironment.getArgument("idUsuario");

            String dbUrl = System.getenv("DB_URL");
            String user = System.getenv("DB_USER");
            String pass = System.getenv("DB_PASSWORD");

            try (Connection conn = DriverManager.getConnection(dbUrl, user, pass)) {
                conn.setAutoCommit(false);
                String checkSql = "SELECT DISPONIBLE FROM LIBROS WHERE ID_LIBRO = ? FOR UPDATE";
                try (PreparedStatement st = conn.prepareStatement(checkSql)) {
                    st.setInt(1, idLibro);
                    try (ResultSet rs = st.executeQuery()) {
                        if (rs.next() && rs.getInt("DISPONIBLE") == 1) {
                            String insertSql = "INSERT INTO PRESTAMOS (ID_LIBRO, ID_USUARIO) VALUES (?, ?)";
                            try (PreparedStatement ins = conn.prepareStatement(insertSql)) {
                                ins.setInt(1, idLibro);
                                ins.setInt(2, idUsuario);
                                ins.executeUpdate();
                            }
                            String updateSql = "UPDATE LIBROS SET DISPONIBLE = 0 WHERE ID_LIBRO = ?";
                            try (PreparedStatement upd = conn.prepareStatement(updateSql)) {
                                upd.setInt(1, idLibro);
                                upd.executeUpdate();
                            }
                            conn.commit();
                            return "Prestamo exitoso";
                        } else {
                            conn.rollback();
                            return "Libro no disponible o no existe";
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                return "Error: " + e.getMessage();
            }
        };
    }

    @FunctionName("graphql")
    public HttpResponseMessage run(
            @HttpTrigger(name = "req", methods = {HttpMethod.POST, HttpMethod.GET}, authLevel = AuthorizationLevel.ANONYMOUS) HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {
        
        context.getLogger().info("Processing GraphQL request.");
        
        if (graphQL == null) {
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR).body("GraphQL schema not initialized").build();
        }

        try {
            String body = request.getBody().orElse("");
            Map<String, Object> requestBody = mapper.readValue(body, new TypeReference<Map<String, Object>>(){});
            String query = (String) requestBody.get("query");
            Map<String, Object> variables = (Map<String, Object>) requestBody.get("variables");

            ExecutionInput executionInput = ExecutionInput.newExecutionInput()
                    .query(query)
                    .variables(variables != null ? variables : new HashMap<>())
                    .build();

            ExecutionResult executionResult = graphQL.execute(executionInput);

            return request.createResponseBuilder(HttpStatus.OK)
                    .header("Content-Type", "application/json")
                    .body(mapper.writeValueAsString(executionResult.toSpecification()))
                    .build();

        } catch (Exception e) {
            context.getLogger().severe("Error: " + e.getMessage());
            return request.createResponseBuilder(HttpStatus.BAD_REQUEST).body("Invalid GraphQL Request: " + e.getMessage()).build();
        }
    }
}
