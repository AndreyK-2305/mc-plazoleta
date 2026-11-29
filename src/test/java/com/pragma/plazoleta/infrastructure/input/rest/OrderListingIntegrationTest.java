package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.password=", "services.users.url=http://127.0.0.1:1"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class OrderListingIntegrationTest {

    private static final long EMPLOYEE = 91L;
    private static final long OTHER_EMPLOYEE = 92L;
    private static final long COLLEAGUE = 93L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-11-29T12:30:00.123456");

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
    @Autowired private IOrderRepository orders;

    private long restaurant;
    private long otherRestaurant;
    private long firstDish;
    private long secondDish;
    private long otherDish;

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
        secondDish = insertDish("Fries", restaurant);
        otherDish = insertDish("Pizza", otherRestaurant);
        jdbc.update("""
                INSERT INTO restaurant_employees (restaurant_id, employee_id) VALUES (?, ?), (?, ?), (?, ?)
                """, restaurant, EMPLOYEE, restaurant, COLLEAGUE, otherRestaurant, OTHER_EMPLOYEE);
    }

    @Test
    void shouldScopeOrdersAndTotalsToTheAuthenticatedEmployeesRestaurant() throws Exception {
        long unassigned = insertOrder(11, restaurant, null, OrderStatus.PENDING, CREATED_AT, firstDish);
        long assigned = insertOrder(12, restaurant, COLLEAGUE, OrderStatus.PENDING, CREATED_AT, secondDish);
        long foreign = insertOrder(13, otherRestaurant, OTHER_EMPLOYEE, OrderStatus.PENDING, CREATED_AT, otherDish);

        mockMvc.perform(request(EMPLOYEE, "PENDING").param("restaurantId", Long.toString(otherRestaurant))
                        .param("employeeId", Long.toString(OTHER_EMPLOYEE)).param("customerId", "13"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(unassigned))
                .andExpect(jsonPath("$.content[0].customerId").value(11))
                .andExpect(jsonPath("$.content[0].restaurantId").value(restaurant))
                .andExpect(jsonPath("$.content[0].employeeId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-11-29T12:30:00.123456Z"))
                .andExpect(jsonPath("$.content[1].id").value(assigned))
                .andExpect(jsonPath("$.content[1].employeeId").value(COLLEAGUE))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1));
        list(COLLEAGUE, "PENDING", 0, 10)
                .andExpect(jsonPath("$.content[0].id").value(unassigned))
                .andExpect(jsonPath("$.content[1].id").value(assigned))
                .andExpect(jsonPath("$.totalElements").value(2));
        list(OTHER_EMPLOYEE, "PENDING", 0, 10)
                .andExpect(jsonPath("$.content[0].id").value(foreign))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void shouldFilterEveryExistingStatusWithoutCountingOtherStatusesOrRestaurants(OrderStatus filter) throws Exception {
        long expected = insertOrder(11, restaurant, null, filter, CREATED_AT, firstDish);
        insertOrder(12, otherRestaurant, null, filter, CREATED_AT, otherDish);
        OrderStatus differentStatus = filter == OrderStatus.PENDING ? OrderStatus.READY : OrderStatus.PENDING;
        insertOrder(13, restaurant, null, differentStatus, CREATED_AT, secondDish);

        list(EMPLOYEE, filter.name(), 0, 1)
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(expected))
                .andExpect(jsonPath("$.content[0].status").value(filter.name()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldLoadItemsWithOneGroupedQueryPerPageAndKeepStableOrder(CapturedOutput output) throws Exception {
        long firstTie = insertOrder(11, restaurant, null, OrderStatus.PENDING, CREATED_AT, secondDish);
        long secondTie = insertOrder(12, restaurant, null, OrderStatus.PENDING, CREATED_AT, firstDish);
        long oldest = insertOrder(13, restaurant, null, OrderStatus.PENDING, CREATED_AT.minusSeconds(1), secondDish);
        jdbc.update("INSERT INTO order_items (order_id, dish_id, quantity) VALUES (?, ?, ?), (?, ?, ?)",
                firstTie, firstDish, 3, oldest, firstDish, 4);
        jdbc.update("UPDATE dishes SET active = 0 WHERE id = ?", firstDish);

        long before = itemSelects(output);
        list(EMPLOYEE, "PENDING", 0, 1)
                .andExpect(jsonPath("$.content[0].id").value(oldest))
                .andExpect(jsonPath("$.content[0].items.length()").value(2))
                .andExpect(jsonPath("$.content[0].items[0].dishId").value(firstDish))
                .andExpect(jsonPath("$.content[0].items[0].quantity").value(4));
        assertEquals(before + 1, itemSelects(output));

        list(EMPLOYEE, "PENDING", 0, 2)
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(oldest))
                .andExpect(jsonPath("$.content[0].items.length()").value(2))
                .andExpect(jsonPath("$.content[1].id").value(firstTie))
                .andExpect(jsonPath("$.content[1].items.length()").value(2))
                .andExpect(jsonPath("$.content[1].items[0].dishId").value(firstDish))
                .andExpect(jsonPath("$.content[1].items[1].dishId").value(secondDish))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        assertEquals(before + 2, itemSelects(output));
        assertTrue(output.getOut().lines().anyMatch(line -> line.startsWith("Hibernate: select ")
                && line.contains(" from order_items ") && line.contains(" in (?,?)")));

        list(EMPLOYEE, "PENDING", 1, 2)
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(secondTie));
    }

    @ParameterizedTest
    @CsvSource({"2,2", "2147483647,2", "2147483647,1"})
    void shouldReturnAnEmptyPageWithFilteredMetadataEvenAtLargeOffsets(int page, int size) throws Exception {
        insertOrder(11, restaurant, null, OrderStatus.PENDING, CREATED_AT, firstDish);
        insertOrder(12, otherRestaurant, null, OrderStatus.PENDING, CREATED_AT, otherDish);
        insertOrder(13, restaurant, null, OrderStatus.READY, CREATED_AT, secondDish);

        list(EMPLOYEE, "PENDING", page, size)
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(page))
                .andExpect(jsonPath("$.size").value(size))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldExecuteTheNativeWindowWithBothFiltersAndA64BitOffsetInMySql() {
        long first = insertOrder(11, restaurant, null, OrderStatus.PENDING, CREATED_AT, firstDish);
        long second = insertOrder(12, restaurant, null, OrderStatus.PENDING, CREATED_AT, secondDish);
        insertOrder(13, otherRestaurant, null, OrderStatus.PENDING, CREATED_AT, otherDish);
        insertOrder(14, restaurant, null, OrderStatus.READY, CREATED_AT, secondDish);

        assertEquals(List.of(first, second), orders.findOrderWindow(restaurant, "PENDING", 0L, 10).stream()
                .map(OrderEntity::getId).toList());
        assertEquals(List.of(), orders.findOrderWindow(restaurant, "PENDING", 3_000_000_000L, 2));
    }

    @Test
    void shouldReturnZeroTotalsWhenNoOrdersMatch() throws Exception {
        insertOrder(11, restaurant, null, OrderStatus.READY, CREATED_AT, firstDish);

        list(EMPLOYEE, "PENDING", 0, 10)
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void shouldRejectEmployeesWithoutAssociationEvenWithARestaurantParameter() throws Exception {
        mockMvc.perform(request(999L, "PENDING").param("restaurantId", Long.toString(restaurant)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Employee is not associated with a restaurant"));
    }

    @ParameterizedTest
    @CsvSource({"-1,10", "0,0", "0,-1", "0,101"})
    void shouldRejectInvalidPagination(int page, int size) throws Exception {
        mockMvc.perform(request(EMPLOYEE, "PENDING").param("page", Integer.toString(page))
                        .param("size", Integer.toString(size)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldPreservePostContractAndLeaveOrdersItemsAndOutboxUnchangedDuringReads() throws Exception {
        String body = "{\"restaurantId\":%d,\"items\":[{\"dishId\":%d,\"quantity\":2}]}".formatted(restaurant, firstDish);
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", EMPLOYEE)))
                .andExpect(status().isForbidden());
        byte[] response = mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 51L)))
                .andExpect(status().isCreated()).andExpect(header().doesNotExist("Location"))
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode created = json.readTree(response);
        assertEquals(Set.of("orderId"), fieldNames(created));
        long orderId = created.path("orderId").asLong();
        assertTrue(orderId > 0);
        var ordersBefore = jdbc.queryForList("SELECT * FROM orders ORDER BY id");
        var itemsBefore = jdbc.queryForList("SELECT * FROM order_items ORDER BY id");
        var eventsBefore = jdbc.queryForList("SELECT * FROM order_outbox ORDER BY event_id");

        list(EMPLOYEE, "PENDING", 0, 10).andExpect(jsonPath("$.content[0].id").value(orderId));

        assertEquals(ordersBefore, jdbc.queryForList("SELECT * FROM orders ORDER BY id"));
        assertEquals(itemsBefore, jdbc.queryForList("SELECT * FROM order_items ORDER BY id"));
        assertEquals(eventsBefore, jdbc.queryForList("SELECT * FROM order_outbox ORDER BY event_id"));
    }

    @Test
    void shouldDocumentTheListingAndPreserveCreationInOpenApi() throws Exception {
        byte[] response = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode api = json.readTree(response);
        JsonNode listing = api.at("/paths/~1orders/get");
        assertTrue(listing.at("/security/0/bearerAuth").isArray());
        assertTrue(listing.path("description").asText().contains("EMPLOYEE"));
        assertTrue(listing.path("description").asText().contains("association"));
        Map<String, JsonNode> parameters = new HashMap<>();
        listing.path("parameters").forEach(p -> parameters.put(p.path("name").asText(), p));
        assertEquals(Set.of("status", "page", "size"), parameters.keySet());
        assertTrue(parameters.get("status").path("required").asBoolean());
        Set<String> states = new HashSet<>();
        parameters.get("status").at("/schema/enum").forEach(state -> states.add(state.asText()));
        assertEquals(Set.of("PENDING", "IN_PREPARATION", "READY", "DELIVERED", "CANCELLED"), states);
        assertPagingSchema(parameters.get("page").path("schema"), 0, Integer.MAX_VALUE, 0);
        assertPagingSchema(parameters.get("size").path("schema"), 1, 100, 10);
        assertEquals(Set.of("200", "400", "401", "403"), fieldNames(listing.path("responses")));

        JsonNode media = listing.at("/responses/200/content/application~1json");
        assertEquals(2, media.at("/example/content/0/items").size());
        JsonNode page = resolveSchema(api, media.path("schema"));
        assertEquals(Set.of("content", "page", "size", "totalElements", "totalPages"), fieldNames(page.path("properties")));
        JsonNode order = resolveSchema(api, page.at("/properties/content/items"));
        assertEquals(Set.of("id", "customerId", "restaurantId", "employeeId", "createdAt", "status", "items"),
                fieldNames(order.path("properties")));
        JsonNode item = resolveSchema(api, order.at("/properties/items/items"));
        assertEquals(Set.of("dishId", "quantity"), fieldNames(item.path("properties")));
        assertTrue(api.at("/paths/~1orders/post/responses/201").isObject());
    }

    private static long itemSelects(CapturedOutput output) {
        return output.getOut().lines().filter(line -> line.startsWith("Hibernate: select ")
                && line.contains(" from order_items ")).count();
    }

    private static void assertPagingSchema(JsonNode schema, int min, int max, int defaultValue) {
        assertEquals("integer", schema.path("type").asText());
        assertEquals(min, schema.path("minimum").asInt(-1));
        assertEquals(max, schema.path("maximum").asInt(-1));
        assertTrue(schema.path("default").isIntegralNumber());
        assertEquals(defaultValue, schema.path("default").asInt());
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static JsonNode resolveSchema(JsonNode api, JsonNode schema) {
        String ref = schema.path("$ref").asText();
        assertTrue(ref.startsWith("#/components/schemas/"), () -> "Missing reference in " + schema);
        return api.at(ref.substring(1));
    }

    private ResultActions list(long employee, String filter, int page, int size) throws Exception {
        return mockMvc.perform(request(employee, filter).param("page", Integer.toString(page))
                        .param("size", Integer.toString(size)))
                .andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder request(long employee, String filter) {
        return get("/orders").param("status", filter).header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", employee));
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

    private long insertOrder(long customerId, long restaurantId, Long assignedEmployee, OrderStatus status,
                             LocalDateTime createdAt, long dishId) {
        jdbc.update("""
                INSERT INTO orders (customer_id, restaurant_id, employee_id, status, created_at) VALUES (?, ?, ?, ?, ?)
                """, customerId, restaurantId, assignedEmployee, status.name(), createdAt);
        long orderId = jdbc.queryForObject("SELECT id FROM orders WHERE customer_id = ?", Long.class, customerId);
        jdbc.update("INSERT INTO order_items (order_id, dish_id, quantity) VALUES (?, ?, 2)", orderId, dishId);
        return orderId;
    }
}
