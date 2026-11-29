package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.password=", "services.users.url=http://127.0.0.1:1"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderAssignmentIntegrationTest {

    private static final long EMPLOYEE = 91L;
    private static final long OTHER_EMPLOYEE = 92L;
    private static final long COLLEAGUE = 93L;

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlConfiguration {
        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    private long restaurant;
    private long otherRestaurant;
    private long firstDish;

    @BeforeEach
    void prepareFixtures() {
        jdbc.update("DELETE FROM order_outbox");
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM restaurant_employees");
        jdbc.update("DELETE FROM dishes");
        jdbc.update("DELETE FROM restaurants");

        restaurant = insertRestaurant("101");
        otherRestaurant = insertRestaurant("102");
        firstDish = insertDish("Burger", restaurant);
        jdbc.update("""
                INSERT INTO restaurant_employees (restaurant_id, employee_id) VALUES (?, ?), (?, ?), (?, ?)
                """, restaurant, EMPLOYEE, restaurant, COLLEAGUE, otherRestaurant, OTHER_EMPLOYEE);
    }


    @Test
    void assignsCreatedOrderAndPreservesAggregate() throws Exception {
        long id = createOrder();
        var original = snapshot(id);
        var items = jdbc.queryForList("SELECT * FROM order_items WHERE order_id = ?", id);
        var initial = events(id);

        assign(id, EMPLOYEE).andExpect(status().isNoContent());

        assertEquals(original, snapshot(id));
        assertEquals(items, jdbc.queryForList("SELECT * FROM order_items WHERE order_id = ?", id));
        assertEquals(initial, jdbc.queryForList("SELECT * FROM order_outbox WHERE order_id = ? AND previous_status IS NULL", id));
        assertAssigned(id, EMPLOYEE);
        assertTrue(jdbc.queryForObject("SELECT occurred_at > (SELECT created_at FROM orders WHERE id = ?) "
                + "FROM order_outbox WHERE order_id = ? AND previous_status IS NOT NULL", Boolean.class, id, id));
        list(EMPLOYEE, "PENDING").andExpect(jsonPath("$.totalElements").value(0));
        list(EMPLOYEE, "IN_PREPARATION").andExpect(jsonPath("$.content[0].id").value(id));
        submitOrder().andExpect(status().isConflict());
        assign(id, EMPLOYEE).andExpect(status().isConflict());
        assertAssigned(id, EMPLOYEE);
    }

    @Test
    void isolatesRestaurantsAndRequiresAssociation() throws Exception {
        long id = createOrder();
        assign(id, OTHER_EMPLOYEE).andExpect(status().isNotFound());
        assign(id, 999L).andExpect(status().isForbidden());
        assign(Long.MAX_VALUE, EMPLOYEE).andExpect(status().isNotFound());
        assertPending(id);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void rejectsNonPendingOrders(OrderStatus current) throws Exception {
        long id = createOrder();
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", current.name(), id);
        assign(id, EMPLOYEE).andExpect(status().isConflict());
        assertEquals(current.name(), jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, id));
        assertNull(assignedEmployee(id));
        assertEquals(1, events(id).size());
    }

    @Test
    void permitsExactlyOneConcurrentAssignment() throws Exception {
        long id = createOrder();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> assignTogether(id, EMPLOYEE, ready, start));
            var second = executor.submit(() -> assignTogether(id, COLLEAGUE, ready, start));
            boolean bothReady = ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            assertTrue(bothReady);
            int firstStatus = first.get(20, TimeUnit.SECONDS);
            int secondStatus = second.get(20, TimeUnit.SECONDS);
            assertEquals(Set.of(204, 409), Set.copyOf(List.of(firstStatus, secondStatus)));
            assertAssigned(id, firstStatus == 204 ? EMPLOYEE : COLLEAGUE);
        }
    }

    @Test
    void rollsBackAssignmentWhenOutboxInsertFails() throws Exception {
        long id = createOrder();
        jdbc.execute("ALTER TABLE order_outbox ADD CONSTRAINT chk_test_assignment CHECK (new_status <> 'IN_PREPARATION')");
        try {
            var failure = assertThrows(jakarta.servlet.ServletException.class, () -> assign(id, EMPLOYEE));
            var cause = org.springframework.core.NestedExceptionUtils.getMostSpecificCause(failure);
            assertTrue(cause.getMessage().contains("chk_test_assignment"));
            assertPending(id);
        } finally {
            jdbc.execute("ALTER TABLE order_outbox DROP CHECK chk_test_assignment");
        }
        assign(id, EMPLOYEE).andExpect(status().isNoContent());
        assertAssigned(id, EMPLOYEE);
    }

    @Test
    void documentsAssignmentSecurityAndResponses() throws Exception {
        var result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
        var operation = json.readTree(result.getResponse().getContentAsByteArray()).at("/paths/~1orders~1{orderId}~1assign/patch");
        assertTrue(operation.at("/security/0/bearerAuth").isArray());
        assertEquals("orderId", operation.at("/parameters/0/name").asText());
        assertEquals("path", operation.at("/parameters/0/in").asText());
        assertTrue(operation.at("/parameters/0/required").asBoolean());
        assertEquals(1, operation.path("parameters").size());
        assertFalse(operation.has("requestBody"));
        for (String code : List.of("204", "400", "401", "403", "404", "409")) {
            assertTrue(operation.path("responses").has(code), code);
        }
    }

    private int assignTogether(long id, long employee, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        return assign(id, employee).andReturn().getResponse().getStatus();
    }

    private ResultActions assign(long id, long employee) throws Exception {
        return mockMvc.perform(patch("/orders/{orderId}/assign", id)
                .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", employee)));
    }

    private ResultActions list(long employee, String filter) throws Exception {
        return mockMvc.perform(get("/orders").param("status", filter)
                .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", employee)))
                .andExpect(status().isOk());
    }

    private ResultActions submitOrder() throws Exception {
        String body = "{\"restaurantId\":%d,\"items\":[{\"dishId\":%d,\"quantity\":2}]}".formatted(restaurant, firstDish);
        return mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 51L)));
    }

    private long createOrder() throws Exception {
        var response = submitOrder().andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("orderId").asLong();
    }

    private Map<String, Object> snapshot(long id) {
        return jdbc.queryForMap("SELECT customer_id, restaurant_id, created_at FROM orders WHERE id = ?", id);
    }

    private List<Map<String, Object>> events(long id) {
        return jdbc.queryForList("SELECT * FROM order_outbox WHERE order_id = ?", id);
    }

    private Long assignedEmployee(long id) {
        return jdbc.queryForObject("SELECT employee_id FROM orders WHERE id = ?", Long.class, id);
    }

    private void assertPending(long id) {
        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, id));
        assertNull(assignedEmployee(id));
        assertEquals(1, events(id).size());
    }

    private void assertAssigned(long id, long employee) {
        assertEquals("IN_PREPARATION", jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, id));
        assertEquals(employee, assignedEmployee(id));
        assertEquals(2, events(id).size());
        var event = jdbc.queryForMap("SELECT * FROM order_outbox WHERE order_id = ? AND previous_status = 'PENDING'", id);
        assertEquals("IN_PREPARATION", event.get("new_status"));
        assertEquals(employee, event.get("employee_id"));
        assertNull(event.get("published_at"));
    }
    private long insertRestaurant(String nit) {
        jdbc.update("""
                INSERT INTO restaurants (nit, owner_id, name, address, phone_number, logo_url)
                VALUES (?, 9, 'Restaurant', 'Main Street', '+573000000000', 'https://example.com/logo.png')
                """, nit);
        return jdbc.queryForObject("SELECT id FROM restaurants WHERE nit = ?", Long.class, nit);
    }

    private long insertDish(String name, long restaurantId) {
        jdbc.update("""
                INSERT INTO dishes (name, price, description, image_url, restaurant_id, category_id, active)
                VALUES (?, 15000, 'Description', 'https://example.com/dish.png', ?,
                        (SELECT id FROM categories WHERE name = 'FAST_FOOD'), 1)
                """, name, restaurantId);
        return jdbc.queryForObject("SELECT id FROM dishes WHERE name = ? AND restaurant_id = ?", Long.class, name, restaurantId);
    }

}
