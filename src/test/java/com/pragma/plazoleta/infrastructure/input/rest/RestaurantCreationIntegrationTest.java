package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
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
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.cloud.openfeign.client.config.users-service.readTimeout=1000"
})
@AutoConfigureMockMvc
class RestaurantCreationIntegrationTest {

    private static final String NIT = "000900123456";
    private static final ExecutorService USERS_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private static final HttpServer USERS_SERVER = startUsersServer();

    @TestConfiguration(proxyBeanMethods = false)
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

    @DynamicPropertySource
    static void registerUsersEndpoint(DynamicPropertyRegistry registry) {
        registry.add("services.users.url", () -> "http://127.0.0.1:" + USERS_SERVER.getAddress().getPort());
    }

    @BeforeEach
    void clearRestaurants() {
        repository.deleteAllInBatch();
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
            "5, 503, Users service is unavailable",
            "6, 502, Invalid response from users service",
            "7, 502, Invalid response from users service",
            "8, 502, Invalid response from users service",
            "9, 502, Invalid response from users service"
    })
    void shouldRejectFailedOwnerLookupWithoutPersisting(Long ownerId, int code, String message) throws Exception {
        submit(requestFor(ownerId))
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(message));

        assertEquals(0L, repository.count());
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

        assertThrows(RestaurantAlreadyExistsException.class,
                () -> persistencePort.saveRestaurant(restaurantWithNit(nit)));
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

    private RestaurantRequestDto requestFor(Long ownerId) {
        return new RestaurantRequestDto("Restaurant 24", NIT, "Main Street 123",
                "+573000000000", "https://example.com/logo.png", ownerId);
    }

    private Restaurant restaurantWithNit(String nit) {
        return new Restaurant("Restaurant 24", nit, "Main Street 123",
                "+573000000000", "https://example.com/logo.png", 1L);
    }

    private ResultActions submit(RestaurantRequestDto request) throws Exception {
        return mockMvc.perform(post("/restaurants")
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
        try (exchange) {
            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            switch (exchange.getRequestURI().getPath()) {
                case "/users/1/role" -> sendJson(exchange, 200, "{\"role\":\"OWNER\"}");
                case "/users/2/role" -> sendJson(exchange, 404, "{\"message\":\"User not found\"}");
                case "/users/3/role" -> sendJson(exchange, 200, "{\"role\":\"CUSTOMER\"}");
                case "/users/4/role" -> sendJson(exchange, 500, "{\"message\":\"Upstream internal error\"}");
                case "/users/5/role" -> stallResponse();
                case "/users/6/role" -> sendJson(exchange, 201, "{\"role\":\"OWNER\"}");
                case "/users/7/role" -> sendJson(exchange, 200, "{\"role\":");
                case "/users/8/role" -> {
                    exchange.getResponseHeaders().set("Location", "/users/1/role");
                    exchange.sendResponseHeaders(302, -1);
                }
                case "/users/9/role" -> sendJson(exchange, 200, "{\"role\":\"\"}");
                default -> exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static void stallResponse() {
        try {
            Thread.sleep(Duration.ofSeconds(3));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
