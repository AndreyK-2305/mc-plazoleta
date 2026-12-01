package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.application.dto.request.OrderItemRequestDto;
import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.OrderJpaAdapter;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.MySQLContainer;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.password=", "services.users.url=http://127.0.0.1:1"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class OrderCreationIntegrationTest {

    private static final long CUSTOMER_ID = 71L;
    private static final String ACTIVE_ORDER_MESSAGE = "Customer already has an active order";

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
    @MockitoSpyBean private OrderJpaAdapter orderPersistence;

    private long restaurantId;
    private long otherRestaurantId;
    private long dishId;
    private long secondDishId;
    private long inactiveDishId;
    private long otherDishId;

    @BeforeEach
    void prepareFixtures() {
        // Reset only the isolated Testcontainers database, in foreign-key order.
        jdbc.update("DELETE FROM order_outbox");
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM dishes");
        jdbc.update("DELETE FROM restaurants");
        restaurantId = insertRestaurant("101");
        otherRestaurantId = insertRestaurant("102");
        dishId = insertDish("Burger", restaurantId, true);
        secondDishId = insertDish("Fries", restaurantId, true);
        inactiveDishId = insertDish("Salad", restaurantId, false);
        otherDishId = insertDish("Pizza", otherRestaurantId, true);
    }

    @Test
    void shouldReturnCommittedOrderIdWithOnePendingEventAndMatchingTimestamp() throws Exception {
        OrderRequestDto request = new OrderRequestDto(restaurantId,
                List.of(new OrderItemRequestDto(dishId, 2), new OrderItemRequestDto(secondDishId, 1)));

        long orderId = expectCreated(request);

        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7"), jdbc.queryForList("""
                SELECT version FROM flyway_schema_history WHERE type = 'SQL' AND success ORDER BY installed_rank
                """, String.class));
        assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(dishId, 2), new OrderItem(secondDishId, 1)));
        assertCounts(1, 2, 1);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "MIXED|400|All dishes must belong to the selected restaurant",
            "INACTIVE|409|Order contains an inactive dish",
            "MISSING_DISH|404|Dish not found",
            "MISSING_RESTAURANT|404|Restaurant not found",
            "DUPLICATE|400|Order must contain only one item per dish"
    }, delimiter = '|')
    void shouldRejectInvalidOrdersWithoutWritingRows(String scenario, int statusCode, String message) throws Exception {
        var activeItem = new OrderItemRequestDto(dishId, 2);
        OrderRequestDto request = switch (scenario) {
            case "MIXED" -> new OrderRequestDto(restaurantId, List.of(activeItem, new OrderItemRequestDto(otherDishId, 1)));
            case "INACTIVE" -> singleDishOrder(restaurantId, inactiveDishId);
            case "MISSING_DISH" -> singleDishOrder(restaurantId, Long.MAX_VALUE);
            case "MISSING_RESTAURANT" -> singleDishOrder(Long.MAX_VALUE, dishId);
            case "DUPLICATE" -> new OrderRequestDto(restaurantId, List.of(activeItem, new OrderItemRequestDto(dishId, 1)));
            default -> throw new IllegalArgumentException(scenario);
        };

        submit(request, CUSTOMER_ID)
                .andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.message").value(message));
        assertCounts(0, 0, 0);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "IN_PREPARATION", "READY"})
    void shouldRejectAnotherActiveOrderAcrossRestaurants(OrderStatus activeStatus) throws Exception {
        long existingId = expectCreated(singleDishOrder(otherRestaurantId, otherDishId));
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", activeStatus.name(), existingId);

        submit(singleDishOrder(restaurantId, dishId), CUSTOMER_ID)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ACTIVE_ORDER_MESSAGE));

        assertCounts(1, 1, 1);
        assertEquals(existingId, jdbc.queryForObject("SELECT id FROM orders WHERE active_customer_id = ?", Long.class, CUSTOMER_ID));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"DELIVERED", "CANCELLED"})
    void shouldAllowNewOrderAfterTerminalOrder(OrderStatus terminalStatus) throws Exception {
        long existingId = expectCreated(singleDishOrder(otherRestaurantId, otherDishId));
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", terminalStatus.name(), existingId);

        long orderId = expectCreated(singleDishOrder(restaurantId, dishId));

        assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(dishId, 1)));
        assertEquals(terminalStatus.name(), jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, existingId));
        assertCounts(2, 2, 2);
    }

    @Test
    void shouldCommitOnlyOneConcurrentOrderFromTheSameCustomerAcrossRestaurants() throws Exception {
        List<MvcResult> results = submitConcurrently(singleDishOrder(restaurantId, dishId),
                singleDishOrder(otherRestaurantId, otherDishId), CUSTOMER_ID);

        assertEquals(List.of(HttpStatus.CREATED.value(), HttpStatus.CONFLICT.value()),
                results.stream().map(result -> result.getResponse().getStatus()).sorted().toList());
        long orderId = createdId(results.getFirst().getResponse().getStatus() == HttpStatus.CREATED.value()
                ? results.getFirst() : results.getLast());
        JsonNode conflict = readResponse(results.getFirst().getResponse().getStatus() == HttpStatus.CONFLICT.value()
                ? results.getFirst() : results.getLast());
        assertEquals(ACTIVE_ORDER_MESSAGE, conflict.path("message").asText());
        assertEquals(Set.of("message"), fieldNames(conflict));

        boolean firstWon = results.getFirst().getResponse().getStatus() == HttpStatus.CREATED.value();
        assertInitialOrder(orderId, CUSTOMER_ID, firstWon ? restaurantId : otherRestaurantId,
                List.of(new OrderItem(firstWon ? dishId : otherDishId, 1)));
        assertCounts(1, 1, 1);
    }

    @Test
    void shouldAcceptConcurrentOrdersFromDifferentCustomers() throws Exception {
        long otherCustomer = CUSTOMER_ID + 1;
        List<MvcResult> results = submitConcurrently(singleDishOrder(restaurantId, dishId),
                singleDishOrder(restaurantId, dishId), otherCustomer);

        assertEquals(List.of(HttpStatus.CREATED.value(), HttpStatus.CREATED.value()),
                results.stream().map(result -> result.getResponse().getStatus()).toList());
        assertInitialOrder(createdId(results.getFirst()), CUSTOMER_ID, restaurantId, List.of(new OrderItem(dishId, 1)));
        assertInitialOrder(createdId(results.getLast()), otherCustomer, restaurantId, List.of(new OrderItem(dishId, 1)));
        assertCounts(2, 2, 2);
    }

    @Test
    void shouldDocumentOrderCreationEndpointAndSecurity() throws Exception {
        JsonNode api = getOpenApiDocument();
        JsonNode orderPath = api.at("/paths/~1orders");
        JsonNode operation = orderPath.path("post");

        assertEquals(Set.of("post", "get"), fieldNames(orderPath));
        assertFalse(api.at("/paths").has("/orders/{id}"));
        assertEquals("Orders", operation.at("/tags/0").asText());
        assertTrue(operation.at("/security/0/bearerAuth").isArray());
        assertTrue(operation.path("parameters").isEmpty());
        String description = operation.path("description").asText();
        assertTrue(description.contains("CUSTOMER"));
        assertTrue(description.contains("PENDING"));
        assertTrue(description.contains("across all restaurants"));
    }

    @Test
    void shouldDocumentOrderCreationRequestExample() throws Exception {
        JsonNode operation = getOpenApiDocument().at("/paths/~1orders/post");
        JsonNode request = operation.at("/requestBody/content/application~1json");
        JsonNode example = request.path("example");
        assertTrue(operation.at("/requestBody/required").asBoolean());
        assertTrue(example.path("restaurantId").isIntegralNumber());
        assertEquals(2, example.path("items").size());
        assertTrue(example.at("/items/0/dishId").isIntegralNumber());
        assertTrue(example.at("/items/0/quantity").isIntegralNumber());
    }

    @Test
    void shouldDocumentStrictOrderRequestSchema() throws Exception {
        JsonNode api = getOpenApiDocument();
        JsonNode request = api.at("/paths/~1orders/post/requestBody/content/application~1json");
        JsonNode orderSchema = resolveSchema(api, request.path("schema"));
        assertClosedSchema(orderSchema, Set.of("restaurantId", "items"));
        assertInteger(orderSchema.at("/properties/restaurantId"), "int64");
        JsonNode itemsSchema = orderSchema.at("/properties/items");
        assertEquals("array", itemsSchema.path("type").asText());
        assertEquals(1, itemsSchema.path("minItems").asInt());
        JsonNode itemSchema = resolveSchema(api, itemsSchema.path("items"));
        assertClosedSchema(itemSchema, Set.of("dishId", "quantity"));
        assertInteger(itemSchema.at("/properties/dishId"), "int64");
        assertInteger(itemSchema.at("/properties/quantity"), "int32");
    }

    @Test
    void shouldDocumentOrderCreationResponseSchema() throws Exception {
        JsonNode api = getOpenApiDocument();
        JsonNode operation = api.at("/paths/~1orders/post");
        JsonNode responses = operation.path("responses");
        assertEquals(Set.of("201", "400", "401", "403", "404", "409"), fieldNames(responses));
        JsonNode response = responses.at("/201/content/application~1json");
        assertTrue(response.at("/example/orderId").isIntegralNumber());
        JsonNode responseFields = resolveSchema(api, response.path("schema")).path("properties");
        assertEquals(Set.of("orderId"), fieldNames(responseFields));
        assertEquals("integer", responseFields.at("/orderId/type").asText());
        assertEquals("int64", responseFields.at("/orderId/format").asText());
    }

    private JsonNode getOpenApiDocument() throws Exception {
        return readResponse(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn());
    }

    private List<MvcResult> submitConcurrently(OrderRequestDto first,
                                               OrderRequestDto second, long secondCustomer) throws Exception {
        CountDownLatch checked = new CountDownLatch(2);
        CountDownLatch proceed = new CountDownLatch(1);
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            boolean active = (Boolean) invocation.callRealMethod();
            assertFalse(active);
            checked.countDown();
            assertTrue(proceed.await(15, TimeUnit.SECONDS), "Both requests must reach the database write");
            return active;
        }).when(orderPersistence).existsActiveOrderByCustomerId(anyLong());

        List<MvcResult> results;
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var firstRequest = executor.submit(() -> submit(first, CUSTOMER_ID).andReturn());
                var secondRequest = executor.submit(() -> submit(second, secondCustomer).andReturn());
                assertTrue(checked.await(15, TimeUnit.SECONDS), "Both transactions must complete the active-order check");
                proceed.countDown();
                results = List.of(firstRequest.get(20, TimeUnit.SECONDS), secondRequest.get(20, TimeUnit.SECONDS));
            } finally {
                proceed.countDown();
            }
        }
        verify(orderPersistence, times(2)).saveOrder(any(Order.class));
        return results;
    }

    private void assertInitialOrder(long orderId, long customer, long restaurant, List<OrderItem> expectedItems) {
        LocalDateTime createdAt = jdbc.queryForObject("""
                SELECT customer_id, restaurant_id, employee_id, status, created_at FROM orders WHERE id = ?
                """, (row, index) -> {
            assertEquals(customer, row.getLong("customer_id"));
            assertEquals(restaurant, row.getLong("restaurant_id"));
            assertNull(row.getObject("employee_id"));
            assertEquals("PENDING", row.getString("status"));
            return row.getObject("created_at", LocalDateTime.class);
        }, orderId);

        assertEquals(expectedItems, jdbc.query("""
                SELECT dish_id, quantity FROM order_items WHERE order_id = ? ORDER BY dish_id
                """, (row, index) -> new OrderItem(row.getLong("dish_id"), row.getInt("quantity")), orderId));
        List<UUID> events = jdbc.query("""
                SELECT event_id, customer_id, restaurant_id, employee_id, previous_status, new_status,
                       occurred_at, published_at FROM order_outbox WHERE order_id = ?
                """, (row, index) -> {
            assertEquals(customer, row.getLong("customer_id"));
            assertEquals(restaurant, row.getLong("restaurant_id"));
            assertNull(row.getObject("employee_id"));
            assertNull(row.getString("previous_status"));
            assertEquals("PENDING", row.getString("new_status"));
            assertEquals(createdAt, row.getObject("occurred_at", LocalDateTime.class));
            assertNull(row.getObject("published_at"));
            return UUID.fromString(row.getString("event_id"));
        }, orderId);
        assertEquals(1, events.size());
    }

    private void assertCounts(long orders, long items, long events) {
        assertEquals(orders, jdbc.queryForObject("SELECT COUNT(*) FROM orders", Long.class));
        assertEquals(items, jdbc.queryForObject("SELECT COUNT(*) FROM order_items", Long.class));
        assertEquals(events, jdbc.queryForObject("SELECT COUNT(*) FROM order_outbox", Long.class));
    }

    private static void assertClosedSchema(JsonNode schema, Set<String> fields) {
        assertTrue(schema.path("additionalProperties").isBoolean());
        assertFalse(schema.path("additionalProperties").asBoolean());
        assertEquals(fields, fieldNames(schema.path("properties")));
        Set<String> required = new HashSet<>();
        schema.path("required").forEach(node -> required.add(node.asText()));
        assertEquals(fields, required);
    }

    private static void assertInteger(JsonNode schema, String format) {
        assertEquals("integer", schema.path("type").asText());
        assertEquals(format, schema.path("format").asText());
        assertEquals(1, schema.path("minimum").asInt());
    }

    private static JsonNode resolveSchema(JsonNode api, JsonNode schema) {
        String reference = schema.path("$ref").asText();
        assertTrue(reference.startsWith("#/components/schemas/"), () -> "Expected schema reference in " + schema);
        return api.at(reference.substring(1));
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private ResultActions submit(OrderRequestDto request, long customerId) throws Exception {
        return mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", customerId))
                .content(json.writeValueAsBytes(request)));
    }

    private long expectCreated(OrderRequestDto request) throws Exception {
        return createdId(submit(request, CUSTOMER_ID).andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location")).andReturn());
    }

    private long createdId(MvcResult result) throws Exception {
        JsonNode body = readResponse(result);
        assertEquals(Set.of("orderId"), fieldNames(body));
        JsonNode id = body.path("orderId");
        assertTrue(id.isIntegralNumber() && id.longValue() > 0);
        return id.longValue();
    }

    private JsonNode readResponse(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static OrderRequestDto singleDishOrder(long restaurant, long dish) {
        return new OrderRequestDto(restaurant, List.of(new OrderItemRequestDto(dish, 1)));
    }

    private long insertRestaurant(String nit) {
        jdbc.update("""
                INSERT INTO restaurants (nit, owner_id, name, address, phone_number, logo_url)
                VALUES (?, 9, 'Restaurant', 'Main Street', '+573000000000', 'https://example.com/logo.png')
                """, nit);
        return Objects.requireNonNull(
                jdbc.queryForObject("SELECT id FROM restaurants WHERE nit = ?", Long.class, nit),
                "Inserted restaurant must have an ID");
    }

    private long insertDish(String name, long restaurant, boolean active) {
        jdbc.update("""
                INSERT INTO dishes (name, price, description, image_url, restaurant_id, category_id, active)
                VALUES (?, 15000, 'Description', 'https://example.com/dish.png', ?,
                        (SELECT id FROM categories WHERE name = 'FAST_FOOD'), ?)
                """, name, restaurant, active);
        return Objects.requireNonNull(
                jdbc.queryForObject("SELECT id FROM dishes WHERE name = ? AND restaurant_id = ?",
                        Long.class, name, restaurant),
                "Inserted dish must have an ID");
    }
}
