package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.support.TestJwt;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.password=", "orders.traceability.enabled=false"})
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderTraceabilityIntegrationTest {
    private static final String EFFICIENCY = "/restaurants/{id}/orders/efficiency";
    private static final String HISTORY = "/orders/{id}/traceability";
    private static final String TOKEN = "fixture-traceability-token";
    private static final String TRANSITIONS = """
            [{"previousStatus":"READY","newStatus":"DELIVERED","occurredAt":"2026-01-01T10:02:00Z"}]
            """;
    private static final ConcurrentLinkedQueue<Call> CALLS = new ConcurrentLinkedQueue<>();
    private static final HttpServer TRACEABILITY = startServer();

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlConfiguration {
        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @DynamicPropertySource
    static void configureServices(DynamicPropertyRegistry registry) {
        registry.add("services.traceability.url", () -> "http://127.0.0.1:" + TRACEABILITY.getAddress().getPort());
        registry.add("services.traceability.internal-token", () -> TOKEN);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedRestaurants() {
        CALLS.clear();
        for (long id = 21; id <= 26; id++) {
            jdbc.update("""
                    INSERT IGNORE INTO restaurants (id, owner_id, phone_number, logo_url, address, name, nit)
                    VALUES (?, 11, '3001234567', 'https://example.test/logo.png', 'Main St', 'Local', ?)
                    """, id, Long.toString(id));
        }
    }

    @AfterAll
    static void stopServer() {
        TRACEABILITY.stop(0);
    }

    @Test
    void ownerReadsMappedMetricsAndEmptyHistory() throws Exception {
        mvc.perform(get(EFFICIENCY, 21).header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.restaurantId").value(21))
                .andExpect(jsonPath("$.totalDeliveredOrders").value(1))
                .andExpect(jsonPath("$.orders[0].totalDurationSeconds").value(120))
                .andExpect(jsonPath("$.orders[0].transitions[0].occurredAt").value("2026-01-01T10:02:00Z"))
                .andExpect(jsonPath("$.employees[0].employeeId").value(81))
                .andExpect(jsonPath("$.employees[0].averagePreparationDurationSeconds").value(70));
        mvc.perform(get(EFFICIENCY, 22).header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orders").isEmpty())
                .andExpect(jsonPath("$.employees").isEmpty()).andExpect(jsonPath("$.totalDeliveredOrders").value(0));
        assertThat(CALLS).containsExactly(
                new Call("/internal/traceability/restaurants/21/efficiency", null, TOKEN),
                new Call("/internal/traceability/restaurants/22/efficiency", null, TOKEN));
    }

    @Test
    void deniesMissingOrWrongIdentityBeforeFeign() throws Exception {
        mvc.perform(get(EFFICIENCY, 21)).andExpect(status().isUnauthorized());
        mvc.perform(get(EFFICIENCY, 21).header("Authorization", "Bearer " + TestJwt.wrongKey()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(EFFICIENCY, 21).header("Authorization", "Bearer " + TestJwt.token(claim -> claim.subject("0"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(EFFICIENCY, 21).header("Authorization", bearer("CUSTOMER", 11)))
                .andExpect(status().isForbidden());
        mvc.perform(get(EFFICIENCY, 21).param("ownerId", "11").header("Authorization", bearer("OWNER", 12)))
                .andExpect(status().isForbidden());
        mvc.perform(get(EFFICIENCY, 999).header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isNotFound());
        mvc.perform(get(EFFICIENCY, 0).header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isBadRequest());
        mvc.perform(get(EFFICIENCY, "abc").header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isBadRequest());
        assertThat(CALLS).isEmpty();
    }

    @Test
    void reportsRemoteFailuresWithoutLeakingResponse() throws Exception {
        mvc.perform(get(EFFICIENCY, 23).header("Authorization", bearer("OWNER", 11)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Traceability service is unavailable"));
        for (long restaurant = 24; restaurant <= 26; restaurant++) {
            mvc.perform(get(EFFICIENCY, restaurant).header("Authorization", bearer("OWNER", 11)))
                    .andExpect(status().isBadGateway())
                    .andExpect(jsonPath("$.message").value("Invalid response from traceability service"));
        }
    }

    @Test
    void forwardsOnlyAuthenticatedCustomerAndHidesForeignHistory() throws Exception {
        mvc.perform(get(HISTORY, 44)).andExpect(status().isUnauthorized());
        mvc.perform(get(HISTORY, 44).header("Authorization", bearer("OWNER", 11))).andExpect(status().isForbidden());
        mvc.perform(get(HISTORY, 0).header("Authorization", bearer("CUSTOMER", 51))).andExpect(status().isBadRequest());
        assertThat(CALLS).isEmpty();
        mvc.perform(get(HISTORY, 44).header("Authorization", bearer("CUSTOMER", 51)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderId").value(44))
                .andExpect(jsonPath("$.transitions[0].newStatus").value("DELIVERED"));
        mvc.perform(get(HISTORY, 44).param("customerId", "51").header("Authorization", bearer("CUSTOMER", 52)))
                .andExpect(status().isNotFound());
        assertThat(CALLS).containsExactly(new Call("/internal/traceability/orders/44", "customerId=51", TOKEN),
                new Call("/internal/traceability/orders/44", "customerId=52", TOKEN));
    }

    private static String bearer(String role, long userId) {
        return "Bearer " + TestJwt.token(role, userId);
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/traceability", exchange -> {
                try (exchange) {
                    var uri = exchange.getRequestURI();
                    String path = uri.getPath();
                    CALLS.add(new Call(path, uri.getQuery(), exchange.getRequestHeaders().getFirst("X-Service-Token")));
                    if (path.contains("/orders/")) {
                        if ("customerId=51".equals(uri.getQuery())) {
                            exchange.getResponseHeaders().set("Content-Type", "application/json");
                            byte[] body = ("""
                                    {"orderId":44,"status":"DELIVERED","transitions":%s}
                                    """.formatted(TRANSITIONS)).getBytes(StandardCharsets.UTF_8);
                            exchange.sendResponseHeaders(200, body.length);
                            exchange.getResponseBody().write(body);
                        } else {
                            exchange.sendResponseHeaders(404, -1);
                        }
                        return;
                    }
                    int restaurant = Integer.parseInt(path.split("/")[4]);
                    if (restaurant == 23) {
                        exchange.sendResponseHeaders(503, -1);
                        return;
                    }
                    if (restaurant == 26) {
                        exchange.sendResponseHeaders(204, -1);
                        return;
                    }
                    String json = switch (restaurant) {
                        case 21 -> """
                                {"restaurantId":21,"totalDeliveredOrders":1,"averageOrderDurationSeconds":120,
                                 "orders":[{"orderId":44,"status":"DELIVERED","employeeId":81,
                                 "totalDurationSeconds":120,"preparationDurationSeconds":70,"transitions":%s}],
                                 "employees":[{"employeeId":81,"employeeEmail":"employee@local.test",
                                 "deliveredOrders":1,"averageOrderDurationSeconds":120,"averagePreparationDurationSeconds":70}]}
                                """.formatted(TRANSITIONS);
                        case 22, 24 -> """
                                {"restaurantId":22,"totalDeliveredOrders":0,"orders":[],"employees":[]}
                                """;
                        default -> "{malformed";
                    };
                    byte[] body = json.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private record Call(String path, String query, String token) {
    }
}
