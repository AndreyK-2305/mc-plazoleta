package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserRoleResponseDto;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import com.pragma.plazoleta.support.TestJwt;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.cloud.openfeign.client.config.users-service.readTimeout=1000"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@ExtendWith(OutputCaptureExtension.class)
class RestaurantCreationIntegrationTest {

    private static final String NIT = "000900123456";
    private static final ExecutorService USERS_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private static final AtomicReference<List<String>> AUTHORIZATION = new AtomicReference<>(List.of());
    private static final AtomicInteger ROLE_LOOKUPS = new AtomicInteger();
    private static final AtomicReference<StalledResponse> ROLE_LOOKUP_STALL = new AtomicReference<>();
    private static final HttpServer USERS_SERVER = startUsersServer();

    @FeignClient(name = "relay-control", url = "${services.users.url}")
    public interface RelayControlClient {

        @GetMapping("/users/1/role")
        UserRoleResponseDto getRole();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableFeignClients(clients = RelayControlClient.class)
    static class MySqlTestConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private IRestaurantRepository repository;

    @Autowired
    private IRestaurantPersistencePort persistencePort;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private IUserFeignClient usersClient;

    @Autowired
    private RelayControlClient controlClient;

    @DynamicPropertySource
    static void registerUsersEndpoint(DynamicPropertyRegistry registry) {
        registry.add("services.users.url", () -> "http://127.0.0.1:" + USERS_SERVER.getAddress().getPort());
    }

    @BeforeEach
    void clearRestaurants() {
        repository.deleteAllInBatch();
        AUTHORIZATION.set(List.of());
        ROLE_LOOKUPS.set(0);
    }

    @AfterAll
    static void stopUsersServer() {
        USERS_SERVER.stop(0);
        USERS_EXECUTOR.shutdownNow();
    }

    @Test
    void shouldCreateRestaurantForOwnerAndPersistAllFields() throws Exception {
        RestaurantRequestDto request = requestFor(1L);
        request.setName("R".repeat(255));
        request.setNit("0".repeat(255));
        request.setAddress("A".repeat(255));
        String logoUrlPrefix = "https://example.com/";
        request.setLogoUrl(logoUrlPrefix + "a".repeat(2048 - logoUrlPrefix.length()));

        submit(request)
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        assertEquals(1L, repository.count());
        RestaurantEntity saved = repository.findAll().getFirst();
        assertNotNull(saved.getId());
        assertEquals(request.getName(), saved.getName());
        assertEquals(request.getNit(), saved.getNit());
        assertEquals(request.getAddress(), saved.getAddress());
        assertEquals(request.getPhoneNumber(), saved.getPhoneNumber());
        assertEquals(request.getLogoUrl(), saved.getLogoUrl());
        assertEquals(request.getOwnerId(), saved.getOwnerId());
    }

    @Test
    void shouldCreateRestaurantColumnsWithFinalTypesAndLengths() {
        Map<String, String> columnTypes = new HashMap<>();
        jdbcTemplate.query("""
                SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'restaurants'
                """, row -> {
            String column = row.getString("COLUMN_NAME");
            assertEquals("NO", row.getString("IS_NULLABLE"), column);
            columnTypes.put(column, row.getString("COLUMN_TYPE"));
        });

        assertEquals(Map.of(
                "id", "bigint",
                "name", "varchar(255)",
                "nit", "varchar(255)",
                "address", "varchar(255)",
                "logo_url", "varchar(2048)",
                "phone_number", "varchar(13)",
                "owner_id", "bigint"
        ), columnTypes);
    }

    @ParameterizedTest
    @CsvSource({
            "2, 404, Restaurant owner not found",
            "3, 400, User must have the OWNER role",
            "4, 502, Invalid response from users service",
            "6, 502, Invalid response from users service",
            "7, 502, Invalid response from users service",
            "8, 502, Invalid response from users service",
            "9, 502, Invalid response from users service",
            "10, 502, Invalid response from users service",
            "11, 502, Invalid response from users service"
    })
    void shouldRejectFailedOwnerLookupWithoutPersisting(Long ownerId, int code, String message) throws Exception {
        submit(requestFor(ownerId))
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(message));

        assertEquals(0L, repository.count());
    }

    @Test
    void shouldReturnServiceUnavailableWhenOwnerLookupTimesOut() throws Exception {
        var response = new StalledResponse(new CountDownLatch(1), new CountDownLatch(1));
        ROLE_LOOKUP_STALL.set(response);
        try {
            submit(requestFor(5L))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value("Users service is unavailable"));

            assertEquals(1, ROLE_LOOKUPS.get());
            assertEquals(1L, response.closed().getCount(), "Users must still be holding the response open");
            assertEquals(0L, repository.count());
        } finally {
            response.release().countDown();
            ROLE_LOOKUP_STALL.set(null);
            assertTrue(response.closed().await(5, TimeUnit.SECONDS), "Users must close the stalled exchange");
        }
    }

    @Test
    void shouldRejectDuplicateNitAndKeepOriginalRestaurant() throws Exception {
        submit(requestFor(1L)).andExpect(status().isCreated());

        RestaurantRequestDto duplicate = requestFor(1L);
        duplicate.setName("Other Restaurant");
        submit(duplicate)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A restaurant with this NIT already exists"));

        assertEquals(1L, repository.count());
        assertEquals("Restaurant 24", repository.findAll().getFirst().getName());
    }

    @Test
    void shouldTranslateRealUniqueIndexViolationFromMySql() {
        String constraintName = jdbcTemplate.queryForObject("""
                SELECT INDEX_NAME
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'restaurants'
                  AND COLUMN_NAME = 'nit' AND NON_UNIQUE = 0 AND SUB_PART IS NULL
                """, String.class);
        assertEquals("uk_restaurants_nit", constraintName);

        String nit = "0".repeat(255);
        persistencePort.saveRestaurant(restaurantWithNit(nit));
        Restaurant duplicate = restaurantWithNit(nit);

        assertThrows(RestaurantAlreadyExistsException.class,
                () -> persistencePort.saveRestaurant(duplicate));
        assertEquals(1L, repository.count());
        assertEquals(nit, repository.findAll().getFirst().getNit());
    }

    @Test
    void shouldPublishRestaurantContractInOpenApi() throws Exception {
        String properties = "$.components.schemas.RestaurantRequestDto.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['502']").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['503']").exists())
                .andExpect(jsonPath(properties + ".nit.example").value(NIT))
                .andExpect(jsonPath(properties + ".name.maxLength").value(255))
                .andExpect(jsonPath(properties + ".nit.maxLength").value(255))
                .andExpect(jsonPath(properties + ".address.maxLength").value(255))
                .andExpect(jsonPath(properties + ".logoUrl.maxLength").value(2048))
                .andExpect(jsonPath(properties + ".phoneNumber.maxLength").value(13));
    }

    @Test
    void shouldSortAndPageTheProjectedCatalogInMySql(CapturedOutput output) throws Exception {
        long zeta = saveListingRestaurant("Zeta", "101");
        long firstBambu = saveListingRestaurant("Bambu", "102");
        long lowerCase = saveListingRestaurant("arbol", "103");
        long accented = saveListingRestaurant("\u00c1RBOL", "104");
        long secondBambu = saveListingRestaurant("Bambu", "105");
        long cacao = saveListingRestaurant("Cacao", "106");
        long delta = saveListingRestaurant("Delta", "107");
        String collation = jdbcTemplate.queryForObject("""
                SELECT COLLATION_NAME FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'restaurants' AND COLUMN_NAME = 'name'
                """, String.class);
        assertEquals("utf8mb4_0900_ai_ci", collation);

        list("0", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(4))
                .andExpect(jsonPath("$.content[0].id").value(lowerCase))
                .andExpect(jsonPath("$.content[1].id").value(accented));

        list("1", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content[0].id").value(firstBambu))
                .andExpect(jsonPath("$.content[1].id").value(secondBambu))
                .andExpect(jsonPath("$.content[0].logoUrl").value("https://example.com/102.png"))
                .andExpect(jsonPath("$.content[0].nit").doesNotExist())
                .andExpect(jsonPath("$.content[0].phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.content[0].address").doesNotExist())
                .andExpect(jsonPath("$.content[0].ownerId").doesNotExist());

        list("2", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(cacao))
                .andExpect(jsonPath("$.content[1].id").value(delta));

        list("3", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(zeta))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(4));

        list("1", "3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content[0].id").value(secondBambu));

        assertTrue(output.getOut().lines().anyMatch(line -> line.matches(
                "Hibernate: select \\w+\\.id,\\s*\\w+\\.name,\\s*\\w+\\.logo_url from restaurants \\w+"
                        + " order by (?:2,\\s*1|\\w+\\.name(?: asc)?,\\s*\\w+\\.id(?: asc)?)"
                        + " limit \\?\\s*,\\s*\\?\\s*")),
                "MySQL must receive only the summary projection with ORDER BY and offset/limit");
        assertEquals(0, ROLE_LOOKUPS.get());
    }

    @Test
    void shouldQueryOnlyRequestedWindowViaNativeOffsetFallback() {
        saveListingRestaurant("Zeta", "201");
        long alpha = saveListingRestaurant("Alpha", "202");
        saveListingRestaurant("Arepas", "203");

        assertEquals(List.of(new RestaurantSummary(alpha, "Alpha", "https://example.com/202.png")),
                repository.findProjectedWindow(0L, 1));
        assertEquals(List.of(), repository.findProjectedWindow(3_000_000_000L, 2));
        assertEquals(0, ROLE_LOOKUPS.get());
    }

    @Test
    void shouldReturnAnEmptyPageForAnEmptyCatalog() throws Exception {
        list("1", "10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
        assertEquals(0, ROLE_LOOKUPS.get());
    }

    @ParameterizedTest
    @CsvSource({"4, 2", "2147483647, 100"})
    void shouldReturnEmptyPageAndCatalogTotalsForOutOfRangePage(int page, int size) throws Exception {
        saveListingRestaurant("Arepas", "301");
        list(Integer.toString(page), Integer.toString(size))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(page))
                .andExpect(jsonPath("$.size").value(size))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @ParameterizedTest
    @CsvSource({"-1,10", "0,0", "0,-1", "0,101"})
    void shouldRejectInvalidPagination(int page, int size) throws Exception {
        list(Integer.toString(page), Integer.toString(size)).andExpect(status().isBadRequest());
        assertEquals(0, ROLE_LOOKUPS.get());
    }

    @Test
    void shouldIgnoreClientSortAndEnforceDefaultOrderingAndPagination() throws Exception {
        saveListingRestaurant("Zeta", "401");
        long alpha = saveListingRestaurant("Arepas", "402");
        mockMvc.perform(get("/restaurants").param("sort", "name,desc")
                        .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.content[0].id").value(alpha));
    }

    @Test
    void shouldDocumentListingAndPreserveRestaurantCreation() throws Exception {
        String operation = "$.paths['/restaurants'].get";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/restaurants'].post.responses['201']").exists())
                .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
                .andExpect(jsonPath(operation + ".responses['200'].content['application/json'].schema").exists())
                .andExpect(jsonPath(operation + ".responses['200'].content['application/json'].example.content[0].name")
                        .value("Arepas del Valle"))
                .andExpect(jsonPath(operation + ".responses['400']").exists())
                .andExpect(jsonPath(operation + ".responses['401']").exists())
                .andExpect(jsonPath(operation + ".responses['403']").exists())
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'page')].schema.type").value(contains("integer")))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'page')].schema.default").value(contains(0)))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'size')].schema.type").value(contains("integer")))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'size')].schema.default").value(contains(10)))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'size')].schema.maximum").value(contains(100)));
    }

    private long saveListingRestaurant(String name, String nit) {
        return repository.saveAndFlush(new RestaurantEntity(null, name, nit, "Private address", "+573000000000",
                "https://example.com/" + nit + ".png", 91L)).getId();
    }

    private ResultActions list(String page, String size) throws Exception {
        return mockMvc.perform(get("/restaurants").param("page", page).param("size", size)
                .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 1L)));
    }

    private RestaurantRequestDto requestFor(Long ownerId) {
        return new RestaurantRequestDto("Restaurant 24", NIT, "Main Street 123",
                "+573000000000", "https://example.com/logo.png", ownerId);
    }

    private Restaurant restaurantWithNit(String nit) {
        return Restaurant.builder()
                .name("Restaurant 24")
                .nit(nit)
                .address("Main Street 123")
                .phoneNumber("+573000000000")
                .logoUrl("https://example.com/logo.png")
                .ownerId(1L)
                .build();
    }

    @ParameterizedTest
    @CsvSource({"OWNER, 403", "EMPLOYEE, 403", "CUSTOMER, 403", "ANONYMOUS, 401"})
    void shouldRequireAdminBeforeCallingUsersOrPersisting(String role, int code) throws Exception {
        String token = "ANONYMOUS".equals(role) ? null : TestJwt.token(role, 99L);

        submit(requestFor(1L), token).andExpect(status().is(code));

        assertEquals(0L, repository.count());
        assertTrue(AUTHORIZATION.get().isEmpty());
    }

    @Test
    void shouldRelayExactlyTheValidatedBearerWithoutLoggingIt(CapturedOutput output) throws Exception {
        String token = TestJwt.token("ADMIN", 99L);

        submit(requestFor(1L), token).andExpect(status().isCreated());

        assertEquals(List.of("Bearer " + token), AUTHORIZATION.get(),
                "Users must receive one Authorization header with the original bearer token");
        assertEquals(1L, repository.count());
        assertTrue(!output.getAll().contains(token), "Bearer token must not appear in logs");
    }

    @Test
    void shouldLimitRelayToUsersFeignClient() {
        String token = TestJwt.token("ADMIN", 99L);
        var auth = new JwtAuthenticationToken(jwtDecoder.decode(token), List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            assertEquals("OWNER", controlClient.getRole().role());
            assertTrue(AUTHORIZATION.get().isEmpty());
            assertEquals("OWNER", usersClient.getUserRole(1L).role());
            assertEquals(List.of("Bearer " + token), AUTHORIZATION.get());
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertEquals("OWNER", usersClient.getUserRole(1L).role());
        assertTrue(AUTHORIZATION.get().isEmpty());
    }

    private ResultActions submit(RestaurantRequestDto request) throws Exception {
        return submit(request, TestJwt.token("ADMIN", 99L));
    }

    private ResultActions submit(RestaurantRequestDto request, String token) throws Exception {
        var builder = post("/restaurants");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(builder
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private static HttpServer startUsersServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/users", RestaurantCreationIntegrationTest::respondToRoleLookup);
            server.setExecutor(USERS_EXECUTOR);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void respondToRoleLookup(HttpExchange exchange) throws IOException {
        StalledResponse stalledResponse = null;
        try (exchange) {
            ROLE_LOOKUPS.incrementAndGet();
            AUTHORIZATION.set(List.copyOf(exchange.getRequestHeaders().getOrDefault("Authorization", List.of())));
            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            switch (exchange.getRequestURI().getPath()) {
                case "/users/1/role" -> sendJson(exchange, 200, "{\"role\":\"OWNER\"}");
                case "/users/2/role" -> sendJson(exchange, 404, "{\"message\":\"User not found\"}");
                case "/users/3/role" -> sendJson(exchange, 200, "{\"role\":\"CUSTOMER\"}");
                case "/users/4/role" -> sendJson(exchange, 500, "{\"message\":\"Upstream internal error\"}");
                case "/users/5/role" -> {
                    stalledResponse = ROLE_LOOKUP_STALL.get();
                    stalledResponse.release().await(10, TimeUnit.SECONDS);
                }
                case "/users/6/role" -> sendJson(exchange, 201, "{\"role\":\"OWNER\"}");
                case "/users/7/role" -> sendJson(exchange, 200, "{\"role\":");
                case "/users/8/role" -> {
                    exchange.getResponseHeaders().set("Location", "/users/1/role");
                    exchange.sendResponseHeaders(302, -1);
                }
                case "/users/9/role" -> sendJson(exchange, 200, "{\"role\":\"\"}");
                case "/users/10/role" -> sendJson(exchange, 401, "{\"message\":\"Unauthorized\"}");
                case "/users/11/role" -> sendJson(exchange, 403, "{\"message\":\"Forbidden\"}");
                default -> exchange.sendResponseHeaders(404, -1);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            if (stalledResponse != null) {
                stalledResponse.closed().countDown();
            }
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private record StalledResponse(CountDownLatch release, CountDownLatch closed) {
    }
}
