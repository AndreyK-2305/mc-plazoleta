package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserFeignClient;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import com.pragma.plazoleta.support.TestJwt;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.cloud.openfeign.client.config.employees-service.readTimeout=1000"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@ExtendWith(OutputCaptureExtension.class)
class EmployeeProvisioningIntegrationTest {

    private static final long FIRST_EMPLOYEE = 100L;
    private static final long ROLE_ID = 37L;
    private static final String SERVICE_TOKEN = "fixture-internal-service-token";
    private static final String PASSWORD = "FixturePassword123";
    private static final ObjectMapper STUB_JSON = new ObjectMapper();
    private static final ExecutorService SERVER_TASKS = Executors.newVirtualThreadPerTaskExecutor();
    private static final Map<UUID, Operation> OPERATIONS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Call> CALLS = new ConcurrentLinkedQueue<>();
    private static final AtomicLong NEXT_ID = new AtomicLong(FIRST_EMPLOYEE);
    private static final AtomicReference<Integer> CREATE_OVERRIDE = new AtomicReference<>();
    private static final AtomicReference<StalledResponse> CREATE_STALL = new AtomicReference<>();
    private static final AtomicInteger ACTIVATION_STATUS = new AtomicInteger(204);
    private static final AtomicBoolean ASSOCIATION_VISIBLE = new AtomicBoolean();
    private static final AtomicReference<JdbcTemplate> STUB_DATABASE = new AtomicReference<>();
    private static final HttpServer USERS = startUsers();

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlTestConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @DynamicPropertySource
    static void configureUsers(DynamicPropertyRegistry registry) {
        registry.add("services.users.url", () -> "http://127.0.0.1:" + USERS.getAddress().getPort());
        registry.add("services.users.internal-token", () -> SERVICE_TOKEN);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;
    @Autowired private IRestaurantRepository restaurants;
    @Autowired private IUserFeignClient roleClient;
    @Autowired private JwtDecoder jwtDecoder;

    private long restaurantId;
    private long otherRestaurantId;
    private String ownerToken;
    private UUID operationId;

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM restaurant_employees");
        restaurants.deleteAllInBatch();
        restaurantId = restaurant("00012345", 1L);
        otherRestaurantId = restaurant("00067890", 2L);
        ownerToken = TestJwt.token("OWNER", 1L);
        operationId = UUID.randomUUID();
        OPERATIONS.clear();
        CALLS.clear();
        NEXT_ID.set(FIRST_EMPLOYEE);
        CREATE_OVERRIDE.set(null);
        ACTIVATION_STATUS.set(204);
        ASSOCIATION_VISIBLE.set(false);
        STUB_DATABASE.set(jdbc);
    }

    @AfterAll
    static void stopUsers() {
        USERS.stop(0);
        SERVER_TASKS.shutdownNow();
    }

    @Test
    void shouldCreateCommitAndActivateAndReplayWithSameEmployeeId(CapturedOutput logs) throws Exception {
        submit(restaurantId, ownerToken, operationId.toString(), request())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(FIRST_EMPLOYEE));
        submit(restaurantId, ownerToken, operationId.toString(), request())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(FIRST_EMPLOYEE));

        assertEquals(1L, associationCount());
        assertEquals(restaurantId, restaurantFor(FIRST_EMPLOYEE));
        assertTrue(ASSOCIATION_VISIBLE.get(), "Activation must observe the committed row through another connection");
        assertTrue(OPERATIONS.get(operationId).active().get());
        assertEquals(List.of("/internal/employees", "/internal/employees/100/activate",
                "/internal/employees", "/internal/employees/100/activate"), CALLS.stream().map(Call::path).toList());
        for (Call call : CALLS) {
            assertEquals(List.of("Bearer " + ownerToken), call.authorization(), "Expected the original bearer");
            assertEquals(List.of(operationId.toString()), call.key());
            assertEquals(List.of(SERVICE_TOKEN), call.serviceToken(), "Expected only the internal credential");
        }
        String output = logs.getAll();
        assertFalse(output.contains(PASSWORD) || output.contains(ownerToken) || output.contains(SERVICE_TOKEN),
                "Provisioning data must not appear in application logs");
    }

    @Test
    void shouldKeepTheInternalCredentialOutOfTheRoleClient() {
        String adminToken = TestJwt.token("ADMIN", 99L);
        var authentication = new JwtAuthenticationToken(jwtDecoder.decode(adminToken),
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        try {
            assertEquals("OWNER", roleClient.getUserRole(1L).role());
        } finally {
            SecurityContextHolder.clearContext();
        }

        Call call = CALLS.remove();
        assertEquals("/users/1/role", call.path());
        assertEquals(List.of("Bearer " + adminToken), call.authorization());
        assertTrue(call.serviceToken().isEmpty());
        assertTrue(call.key().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, 403", "EMPLOYEE, 403", "CUSTOMER, 403", "ANONYMOUS, 401"})
    void shouldRequireTheOwnerRole(String role, int code) throws Exception {
        String token = "ANONYMOUS".equals(role) ? null : TestJwt.token(role, 1L);
        submit(restaurantId, token, operationId.toString(), request()).andExpect(status().is(code));

        assertNoProvisioning();
    }

    @Test
    void shouldRejectMissingOrForeignRestaurantBeforeCallingUsers() throws Exception {
        submit(Long.MAX_VALUE, ownerToken, operationId.toString(), request()).andExpect(status().isNotFound());
        submit(otherRestaurantId, ownerToken, operationId.toString(), request()).andExpect(status().isForbidden());

        assertNoProvisioning();
    }

    @ParameterizedTest
    @CsvSource({
            "name, ''", "lastName, ''", "documentNumber, 12X", "phoneNumber, 12+3",
            "email, malformed", "ownerId, 2"
    })
    void shouldRejectInvalidEmployeeData(String field, String value) throws Exception {
        submit(restaurantId, ownerToken, operationId.toString(), request().put(field, value))
                .andExpect(status().isBadRequest());

        assertNoProvisioning();
    }

    @Test
    void shouldRequireCanonicalUuidAndPositiveRoleId() throws Exception {
        submit(restaurantId, ownerToken, null, request()).andExpect(status().isBadRequest());
        submit(restaurantId, ownerToken, "1-1-1-1-1", request()).andExpect(status().isBadRequest());
        submit(restaurantId, ownerToken, operationId.toString(), request().put("roleId", 0))
                .andExpect(status().isBadRequest());

        assertNoProvisioning();
    }

    @Test
    void shouldEnforcePasswordLimitInUtf8Bytes() throws Exception {
        submit(restaurantId, ownerToken, operationId.toString(), request().put("password", "\u00e9".repeat(37)))
                .andExpect(status().isBadRequest());
        assertNoProvisioning();

        submit(restaurantId, ownerToken, operationId.toString(), request().put("password", "\u00e9".repeat(36)))
                .andExpect(status().isCreated());
        assertEquals(1L, associationCount());
    }

    @ParameterizedTest
    @CsvSource({"400,400", "409,409", "401,502", "403,502", "404,502", "500,502", "202,502", "200,502", "201,502"})
    void shouldNotAssociateOrActivateWhenCreationFails(int remoteStatus, int expectedStatus) throws Exception {
        CREATE_OVERRIDE.set(remoteStatus);
        submit(restaurantId, ownerToken, operationId.toString(), request()).andExpect(status().is(expectedStatus));

        assertEquals(0L, associationCount());
        assertTrue(OPERATIONS.isEmpty());
        assertEquals(List.of("/internal/employees"), CALLS.stream().map(Call::path).toList());
    }

    @Test
    void shouldReturnServiceUnavailableWhenEmployeeCreationTimesOut() throws Exception {
        var response = new StalledResponse(new CountDownLatch(1), new CountDownLatch(1));
        CREATE_STALL.set(response);
        try {
            submit(restaurantId, ownerToken, operationId.toString(), request())
                    .andExpect(status().isServiceUnavailable());

            assertEquals(List.of("/internal/employees"), CALLS.stream().map(Call::path).toList());
            assertEquals(1L, response.closed().getCount(), "Users must still be holding the response open");
            assertEquals(0L, associationCount());
            assertTrue(OPERATIONS.isEmpty());
        } finally {
            response.release().countDown();
            CREATE_STALL.set(null);
            assertTrue(response.closed().await(5, TimeUnit.SECONDS), "Users must close the stalled exchange");
        }
    }

    @Test
    void shouldRejectChangedPayloadForTheSameOperation() throws Exception {
        submit(restaurantId, ownerToken, operationId.toString(), request()).andExpect(status().isCreated());
        submit(restaurantId, ownerToken, operationId.toString(), request().put("email", "different@example.com"))
                .andExpect(status().isConflict());

        assertEquals(1L, associationCount());
        assertEquals(3, CALLS.size());
        assertEquals(1, OPERATIONS.size());
    }

    @Test
    void shouldEnforceUniqueEmployeeAndKeepTheExistingRestaurantOnConflict() throws Exception {
        jdbc.update("INSERT INTO restaurant_employees (restaurant_id, employee_id) VALUES (?, ?)",
                otherRestaurantId, FIRST_EMPLOYEE);

        submit(restaurantId, ownerToken, operationId.toString(), request()).andExpect(status().isConflict());

        assertEquals(otherRestaurantId, restaurantFor(FIRST_EMPLOYEE));
        assertFalse(OPERATIONS.get(operationId).active().get());
        assertEquals(1, CALLS.size());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO restaurant_employees (restaurant_id, employee_id) VALUES (?, ?)",
                restaurantId, FIRST_EMPLOYEE));
        assertEquals(1L, associationCount());
    }

    @Test
    void shouldRecoverAfterARolledBackLocalAssociation() throws Exception {
        jdbc.execute("ALTER TABLE restaurant_employees ADD CONSTRAINT reject_fixture_association CHECK (employee_id = 0)");
        try {
            ServletException failure = assertThrows(ServletException.class,
                    () -> submit(restaurantId, ownerToken, operationId.toString(), request()));
            SQLException rejected = assertInstanceOf(SQLException.class,
                    NestedExceptionUtils.getMostSpecificCause(failure));
            assertEquals(3819, rejected.getErrorCode());

            assertEquals(0L, associationCount());
            assertFalse(OPERATIONS.get(operationId).active().get());
            assertEquals(1, CALLS.size());
        } finally {
            jdbc.execute("ALTER TABLE restaurant_employees DROP CHECK reject_fixture_association");
        }

        submit(restaurantId, ownerToken, operationId.toString(), request())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.employeeId").value(FIRST_EMPLOYEE));
        assertEquals(1L, associationCount());
        assertTrue(OPERATIONS.get(operationId).active().get());
    }

    @Test
    void shouldResumeActivationAfterARemoteFailure() throws Exception {
        ACTIVATION_STATUS.set(500);
        submit(restaurantId, ownerToken, operationId.toString(), request()).andExpect(status().isBadGateway());
        assertEquals(1L, associationCount());
        assertTrue(ASSOCIATION_VISIBLE.get());
        assertFalse(OPERATIONS.get(operationId).active().get());

        ACTIVATION_STATUS.set(204);
        submit(restaurantId, TestJwt.token("OWNER", 1L), operationId.toString(), request())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.employeeId").value(FIRST_EMPLOYEE));
        assertEquals(1L, associationCount());
        assertTrue(OPERATIONS.get(operationId).active().get());
    }

    @Test
    void shouldSerializeConcurrentAssociationAttemptsForTheSameOperation() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = requests.submit(() -> performConcurrentRequest(start));
            var second = requests.submit(() -> performConcurrentRequest(start));
            start.countDown();
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }
        assertEquals(1, OPERATIONS.size());
        assertEquals(1L, associationCount());
        assertTrue(OPERATIONS.get(operationId).active().get());
        assertTrue(ASSOCIATION_VISIBLE.get());
    }

    @Test
    void shouldPublishThePublicEmployeeContractWithoutInternalCredential() throws Exception {
        String operation = "$.paths['/restaurants/{restaurantId}/employees'].post";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
                .andExpect(jsonPath(operation + ".responses['201']").exists())
                .andExpect(jsonPath(operation + ".responses['409']").exists())
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'Idempotency-Key')].schema.format").value("uuid"))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Service-Token')]").isEmpty());
    }

    private String performConcurrentRequest(CountDownLatch start) throws Exception {
        start.await();
        return submit(restaurantId, ownerToken, operationId.toString(), request())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private void assertNoProvisioning() {
        assertTrue(CALLS.isEmpty());
        assertEquals(0L, associationCount());
    }

    private long associationCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM restaurant_employees", Long.class);
    }

    private long restaurantFor(long employeeId) {
        return jdbc.queryForObject("SELECT restaurant_id FROM restaurant_employees WHERE employee_id = ?",
                Long.class, employeeId);
    }

    private long restaurant(String nit, long ownerId) {
        return restaurants.saveAndFlush(new RestaurantEntity(null, "Fixture restaurant", nit, "Main Street",
                "+573000000000", "https://example.com/logo.png", ownerId)).getId();
    }

    private ObjectNode request() {
        return json.createObjectNode().put("name", "Carlos").put("lastName", "Perez")
                .put("documentNumber", "00123456").put("phoneNumber", "+573000000000")
                .put("email", "employee@example.com").put("roleId", ROLE_ID).put("password", PASSWORD);
    }

    private ResultActions submit(long restaurant, String token, String key, ObjectNode body) throws Exception {
        var request = post("/restaurants/{restaurantId}/employees", restaurant)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request);
    }

    private static HttpServer startUsers() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", EmployeeProvisioningIntegrationTest::respond);
            server.setExecutor(SERVER_TASKS);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void respond(HttpExchange exchange) throws IOException {
        StalledResponse stalledResponse = null;
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            Headers headers = exchange.getRequestHeaders();
            CALLS.add(new Call(path, values(headers, "Authorization"), values(headers, "Idempotency-Key"),
                    values(headers, "X-Service-Token")));

            if ("/users/1/role".equals(path) && "GET".equals(exchange.getRequestMethod())) {
                send(exchange, 200, "{\"role\":\"OWNER\"}");
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod()) || !SERVICE_TOKEN.equals(headers.getFirst("X-Service-Token"))
                    || headers.getFirst("Authorization") == null) {
                send(exchange, 403, "{}");
                return;
            }

            UUID key = UUID.fromString(headers.getFirst("Idempotency-Key"));
            JsonNode body = STUB_JSON.readTree(exchange.getRequestBody());
            if ("/internal/employees".equals(path)) {
                stalledResponse = CREATE_STALL.get();
                if (stalledResponse == null) {
                    create(exchange, key, body);
                } else {
                    stalledResponse.release().await(10, TimeUnit.SECONDS);
                }
                return;
            }

            Operation operation = OPERATIONS.get(key);
            if (operation == null || !path.equals("/internal/employees/" + operation.id() + "/activate")
                    || body.size() != 1 || body.path("restaurantId").asLong() != operation.body().path("restaurantId").asLong()) {
                send(exchange, 409, "{}");
                return;
            }
            Long committedRows = STUB_DATABASE.get().queryForObject("""
                    SELECT COUNT(*) FROM restaurant_employees WHERE employee_id = ? AND restaurant_id = ?
                    """, Long.class, operation.id(), body.path("restaurantId").asLong());
            if (!Long.valueOf(1).equals(committedRows)) {
                send(exchange, 500, "{}");
                return;
            }
            ASSOCIATION_VISIBLE.set(true);
            int status = ACTIVATION_STATUS.get();
            if (status == 204) {
                operation.active().set(true);
            }
            send(exchange, status, "{}");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            if (stalledResponse != null) {
                stalledResponse.closed().countDown();
            }
        }
    }

    private static void create(HttpExchange exchange, UUID key, JsonNode body) throws IOException {
        Integer override = CREATE_OVERRIDE.get();
        if (override != null) {
            send(exchange, override, "{\"employeeId\":\"invalid\"}");
            return;
        }
        if (body.has("ownerId") || body.path("roleId").asLong() != ROLE_ID || !body.hasNonNull("password")
                || body.path("restaurantId").asLong() <= 0) {
            send(exchange, 400, "{}");
            return;
        }
        Operation proposed = new Operation(NEXT_ID.getAndIncrement(), body, new AtomicBoolean());
        Operation existing = OPERATIONS.putIfAbsent(key, proposed);
        if (existing != null && !existing.body().equals(body)) {
            send(exchange, 409, "{}");
            return;
        }
        long employeeId = existing == null ? proposed.id() : existing.id();
        send(exchange, existing == null ? 201 : 200, "{\"employeeId\":" + employeeId + "}");
    }

    private static List<String> values(Headers headers, String name) {
        return List.copyOf(headers.getOrDefault(name, List.of()));
    }

    private static void send(HttpExchange exchange, int status, String json) throws IOException {
        if (status == 204) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private record StalledResponse(CountDownLatch release, CountDownLatch closed) {
    }

    private record Operation(long id, JsonNode body, AtomicBoolean active) {
    }

    private record Call(String path, List<String> authorization, List<String> key, List<String> serviceToken) {
    }
}
