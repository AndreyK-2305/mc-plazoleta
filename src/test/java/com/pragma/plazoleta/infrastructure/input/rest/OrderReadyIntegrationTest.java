package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.support.TestJwt;
import com.pragma.plazoleta.domain.model.DeliveryResult;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import org.testcontainers.containers.MySQLContainer;
import java.time.Instant;

import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "services.users.url=http://127.0.0.1:1",
        "services.messaging.url=http://127.0.0.1:1",
        "orders.notifications.enabled=false"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderReadyIntegrationTest {

    private static final long CUSTOMER_ID = 71L;

    private static final long EMPLOYEE_ID = 91L;

    private static final long OTHER_EMPLOYEE_ID = 92L;

    private static final long COLLEAGUE_ID = 93L;

    private static final long UNASSOCIATED_EMPLOYEE_ID = 99L;

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {

            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private IOrderServicePort orderService;

    @Autowired
    private IDeliveryPinPort deliveryPinPort;

    @Autowired
    private IOrderNotificationPersistencePort notificationPersistencePort;

    @MockitoBean
    private ICustomerContactPort customerContactPort;

    @MockitoBean
    private IMessagingServicePort messagingServicePort;

    private long restaurantId;

    private long otherRestaurantId;

    private long dishId;

    private ResultActions cancel(
            long orderId,
            long customerId
    ) throws Exception {

        return mockMvc.perform(
                patch("/orders/{orderId}/cancel", orderId)
                        .header(
                                "Authorization",
                                bearer("CUSTOMER", customerId)
                        )
        );
    }

    @BeforeEach
    void prepareFixtures() {

        jdbc.update("DELETE FROM order_notifications");
        jdbc.update("DELETE FROM order_outbox");
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM restaurant_employees");
        jdbc.update("DELETE FROM dishes");
        jdbc.update("DELETE FROM restaurants");

        restaurantId = insertRestaurant("101");

        otherRestaurantId = insertRestaurant("102");

        dishId = insertDish("Burger", restaurantId);

        jdbc.update("""
                INSERT INTO restaurant_employees (
                    restaurant_id,
                    employee_id
                )
                VALUES (?, ?), (?, ?), (?, ?)
                """,
                restaurantId,
                EMPLOYEE_ID,
                restaurantId,
                COLLEAGUE_ID,
                otherRestaurantId,
                OTHER_EMPLOYEE_ID
        );
    }

    // ==========================================
    // SUCCESSFUL READY TRANSITION
    // ==========================================

    @Test
    void shouldMarkOrderAsReadyAndReturnNoContent()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertEquals(
                "READY",
                orderStatus(orderId)
        );

        assertEquals(
                EMPLOYEE_ID,
                assignedEmployee(orderId)
        );

        String hash = pinHash(orderId);

        assertNotNull(hash);

        assertTrue(hash.matches("[0-9a-f]{64}"));

        assertEquals(
                3L,
                eventCount(orderId)
        );

        assertEquals(
                1L,
                notificationCount(orderId)
        );

        assertEquals(
                "PENDING",
                jdbc.queryForObject("""
                        SELECT status
                        FROM order_notifications
                        WHERE order_id = ?
                        """, String.class, orderId)
        );

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldMoveOrderFromPreparationToReadyListing()
            throws Exception {

        long orderId = createPreparingOrder();

        listOrders(EMPLOYEE_ID, "IN_PREPARATION")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(orderId));

        listOrders(EMPLOYEE_ID, "READY")
                .andExpect(jsonPath("$.totalElements").value(0));

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isNoContent());

        listOrders(EMPLOYEE_ID, "IN_PREPARATION")
                .andExpect(jsonPath("$.totalElements").value(0));

        listOrders(EMPLOYEE_ID, "READY")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(orderId))
                .andExpect(jsonPath("$.content[0].status").value("READY"))
                .andExpect(jsonPath("$.content[0].employeeId").value(EMPLOYEE_ID));
    }

    @Test
    void shouldKeepReadyOrderActiveForCustomer()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isNoContent());

        String body = """
                {
                    "restaurantId": %d,
                    "items": [
                        {
                            "dishId": %d,
                            "quantity": 1
                        }
                    ]
                }
                """.formatted(restaurantId, dishId);

        mockMvc.perform(
                        post("/orders")
                                .contentType("application/json")
                                .content(body)
                                .header(
                                        "Authorization",
                                        bearer("CUSTOMER", CUSTOMER_ID)
                                )
                )
                .andExpect(status().isConflict());

        assertEquals("READY", orderStatus(orderId));

        assertEquals(1L, notificationCount(orderId));
    }

    // ==========================================
    // SENSITIVE DATA PROTECTION
    // ==========================================

    @Test
    void shouldNotExposePinOrNotificationDataInOrderListing()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isNoContent());

        var response = listOrders(EMPLOYEE_ID, "READY")
                .andReturn()
                .getResponse();

        var order = json.readTree(
                response.getContentAsByteArray()
        ).path("content").get(0);

        assertNotNull(order);

        Set<String> fields = new HashSet<>();

        order.fieldNames().forEachRemaining(fields::add);

        assertEquals(
                Set.of(
                        "id",
                        "customerId",
                        "restaurantId",
                        "employeeId",
                        "createdAt",
                        "status",
                        "items"
                ),
                fields
        );

        assertFalse(order.has("pin"));

        assertFalse(order.has("deliveryPinHash"));

        assertFalse(order.has("encryptedPin"));

        assertFalse(order.has("phoneNumber"));

        assertFalse(order.has("notificationId"));

        assertFalse(order.has("providerMessageId"));
    }

    // ==========================================
    // AUTHENTICATION AND AUTHORIZATION
    // ==========================================

    @Test
    void shouldRejectRequestWithoutBearerToken()
            throws Exception {

        long orderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                )
                .andExpect(status().isUnauthorized());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldRejectMalformedBearerToken()
            throws Exception {

        long orderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                                .header(
                                        "Authorization",
                                        "Bearer invalid-token"
                                )
                )
                .andExpect(status().isUnauthorized());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldRejectTokenSignedWithUntrustedKey()
            throws Exception {

        long orderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwt.wrongKey()
                                )
                )
                .andExpect(status().isUnauthorized());

        assertPreparingWithoutNotification(orderId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ADMIN",
            "OWNER",
            "CUSTOMER"
    })
    void shouldRequireEmployeeRole(String role)
            throws Exception {

        long orderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                                .header(
                                        "Authorization",
                                        bearer(role, EMPLOYEE_ID)
                                )
                )
                .andExpect(status().isForbidden());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldRejectEmployeeWithoutRestaurantAssociation()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(
                orderId,
                UNASSOCIATED_EMPLOYEE_ID
        ).andExpect(status().isForbidden());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldNotExposeOrdersFromAnotherRestaurant()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(
                orderId,
                OTHER_EMPLOYEE_ID
        ).andExpect(status().isNotFound());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldRejectColleagueWhoIsNotAssignedToOrder()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(
                orderId,
                COLLEAGUE_ID
        ).andExpect(status().isForbidden());

        assertPreparingWithoutNotification(orderId);
    }

    @Test
    void shouldUseAuthenticatedEmployeeInsteadOfClientProvidedEmployee()
            throws Exception {

        long orderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                                .param(
                                        "employeeId",
                                        String.valueOf(EMPLOYEE_ID)
                                )
                                .header(
                                        "Authorization",
                                        bearer("EMPLOYEE", COLLEAGUE_ID)
                                )
                )
                .andExpect(status().isForbidden());

        assertPreparingWithoutNotification(orderId);
    }

    // ==========================================
    // REQUEST VALIDATION
    // ==========================================

    @ParameterizedTest
    @ValueSource(strings = {
            "0",
            "-1",
            "abc",
            "1.5",
            "9223372036854775808"
    })
    void shouldRejectInvalidOrderIdentifiers(String orderId)
            throws Exception {

        long existingOrderId = createPreparingOrder();

        mockMvc.perform(
                        patch("/orders/{orderId}/ready", orderId)
                                .header(
                                        "Authorization",
                                        bearer("EMPLOYEE", EMPLOYEE_ID)
                                )
                )
                .andExpect(status().isBadRequest());

        assertPreparingWithoutNotification(existingOrderId);
    }

    @Test
    void shouldReturnNotFoundForMissingOrder()
            throws Exception {

        markReady(
                Long.MAX_VALUE,
                EMPLOYEE_ID
        ).andExpect(status().isNotFound());

        assertEquals(
                0L,
                count("SELECT COUNT(*) FROM order_notifications")
        );

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    // ==========================================
    // ORDER STATE VALIDATION
    // ==========================================

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {
                    "PENDING",
                    "CANCELLED",
                    "DELIVERED"
            }
    )
    void shouldRejectOrdersOutsidePreparation(OrderStatus status)
            throws Exception {

        long orderId = createOrder();

        if (status != OrderStatus.PENDING) {

            jdbc.update("""
                    UPDATE orders
                    SET status = ?
                    WHERE id = ?
                    """, status.name(), orderId);
        }

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(
                        org.springframework.test.web.servlet
                                .result.MockMvcResultMatchers
                                .status().isConflict()
                );

        assertEquals(
                status.name(),
                orderStatus(orderId)
        );

        assertNull(pinHash(orderId));

        assertEquals(1L, eventCount(orderId));

        assertEquals(0L, notificationCount(orderId));

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldRejectRepeatedReadyRequestWithoutGeneratingAnotherPin()
            throws Exception {

        long orderId = createPreparingOrder();

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isNoContent());

        String originalHash = pinHash(orderId);

        byte[] originalEncryptedPin = jdbc.queryForObject("""
                SELECT encrypted_pin
                FROM order_notifications
                WHERE order_id = ?
                """, byte[].class, orderId);

        String originalNotificationId = jdbc.queryForObject("""
                SELECT notification_id
                FROM order_notifications
                WHERE order_id = ?
                """, String.class, orderId);

        markReady(orderId, EMPLOYEE_ID)
                .andExpect(status().isConflict());

        assertEquals(
                originalHash,
                pinHash(orderId)
        );

        assertArrayEquals(
                originalEncryptedPin,
                jdbc.queryForObject("""
                        SELECT encrypted_pin
                        FROM order_notifications
                        WHERE order_id = ?
                        """, byte[].class, orderId)
        );

        assertEquals(
                originalNotificationId,
                jdbc.queryForObject("""
                        SELECT notification_id
                        FROM order_notifications
                        WHERE order_id = ?
                        """, String.class, orderId)
        );

        assertEquals("READY", orderStatus(orderId));

        assertEquals(3L, eventCount(orderId));

        assertEquals(1L, notificationCount(orderId));

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    // ==========================================
    // OPENAPI CONTRACT
    // ==========================================

    @Test
    void shouldDocumentReadyEndpointAndBearerSecurity()
            throws Exception {

        var response = mockMvc.perform(
                        get("/v3/api-docs")
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();

        var operation = json.readTree(
                response.getContentAsByteArray()
        ).at("/paths/~1orders~1{orderId}~1ready/patch");

        assertFalse(operation.isMissingNode());

        assertTrue(
                operation.at("/security/0/bearerAuth").isArray()
        );

        assertEquals(
                1,
                operation.path("parameters").size()
        );

        var parameter = operation.path("parameters").get(0);

        assertEquals(
                "orderId",
                parameter.path("name").asText()
        );

        assertEquals(
                "path",
                parameter.path("in").asText()
        );

        assertTrue(
                parameter.path("required").asBoolean()
        );

        assertEquals(
                "integer",
                parameter.at("/schema/type").asText()
        );

        assertEquals(
                "int64",
                parameter.at("/schema/format").asText()
        );

        assertFalse(operation.has("requestBody"));

        for (String code : List.of(
                "204",
                "400",
                "401",
                "403",
                "404",
                "409"
        )) {

            assertTrue(
                    operation.path("responses").has(code),
                    "Missing response code: " + code
            );
        }

        assertFalse(
                operation.at("/responses/204/content")
                        .isObject()
                        && !operation.at("/responses/204/content")
                        .isEmpty()
        );
    }

    @Test
    void shouldPreservePreviousOrderEndpointsInOpenApi()
            throws Exception {

        var response = mockMvc.perform(
                        get("/v3/api-docs")
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();

        var documentation = json.readTree(
                response.getContentAsByteArray()
        );

        assertFalse(
                documentation.at("/paths/~1orders/post")
                        .isMissingNode()
        );

        assertFalse(
                documentation.at("/paths/~1orders/get")
                        .isMissingNode()
        );

        assertFalse(
                documentation.at("/paths/~1orders~1{orderId}~1assign/patch")
                        .isMissingNode()
        );

        assertFalse(
                documentation.at("/paths/~1orders~1{orderId}~1ready/patch")
                        .isMissingNode()
        );
    }

    @Test
    void shouldDeliverOrderAndInvalidatePin() throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertEquals("DELIVERED", orderStatus(orderId));

        assertNull(pinHash(orderId));

        assertEquals(0, failedPinAttempts(orderId));

        assertEquals(4L, eventCount(orderId));

        assertEquals(
                "CANCELLED",
                jdbc.queryForObject("""
                    SELECT status FROM order_notifications
                    WHERE order_id = ?
                    """, String.class, orderId)
        );

        assertNull(jdbc.queryForObject("""
            SELECT encrypted_pin FROM order_notifications
            WHERE order_id = ?
            """, byte[].class, orderId));

        verifyNoInteractions(customerContactPort, messagingServicePort);
    }

    @Test
    void shouldPersistFailedAttemptsAndTemporarilyLockDelivery()
            throws Exception {

        long orderId = createReadyOrder();

        String correctPin = getDeliveryPin(orderId);

        String wrongPin = correctPin.equals("000000")
                ? "111111"
                : "000000";

        for (int attempt = 1; attempt <= 4; attempt++) {

            deliver(orderId, EMPLOYEE_ID, wrongPin)
                    .andExpect(status().isBadRequest());

            assertEquals(attempt, failedPinAttempts(orderId));
            assertEquals("READY", orderStatus(orderId));
        }

        deliver(orderId, EMPLOYEE_ID, wrongPin)
                .andExpect(status().isTooManyRequests());

        assertEquals(5, failedPinAttempts(orderId));

        deliver(orderId, EMPLOYEE_ID, correctPin)
                .andExpect(status().isTooManyRequests());

        assertEquals("READY", orderStatus(orderId));
        assertEquals(3L, eventCount(orderId));
        assertEquals(5, failedPinAttempts(orderId));

        jdbc.update("""
            UPDATE orders
            SET delivery_pin_locked_until =
                UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE
            WHERE id = ?
            """, orderId);

        deliver(orderId, EMPLOYEE_ID, correctPin)
                .andExpect(status().isNoContent());

        assertEquals("DELIVERED", orderStatus(orderId));
        assertEquals(0, failedPinAttempts(orderId));
    }

    @Test
    void shouldRejectDeliveryByUnauthorizedEmployees()
            throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        deliver(orderId, COLLEAGUE_ID, pin)
                .andExpect(status().isForbidden());

        deliver(orderId, OTHER_EMPLOYEE_ID, pin)
                .andExpect(status().isNotFound());

        deliver(orderId, UNASSOCIATED_EMPLOYEE_ID, pin)
                .andExpect(status().isForbidden());

        assertEquals("READY", orderStatus(orderId));
        assertEquals(0, failedPinAttempts(orderId));
        assertEquals(3L, eventCount(orderId));
    }

    @Test
    void shouldRejectDeliveryBeforeOrderIsReady()
            throws Exception {

        long orderId = createPreparingOrder();

        deliver(orderId, EMPLOYEE_ID, "123456")
                .andExpect(status().isConflict());

        assertEquals("IN_PREPARATION", orderStatus(orderId));
    }

    @Test
    void shouldRejectRepeatedDelivery()
            throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isNoContent());

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isConflict());

        assertEquals("DELIVERED", orderStatus(orderId));
        assertEquals(4L, eventCount(orderId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "OWNER", "CUSTOMER"})
    void shouldRequireEmployeeRoleForDelivery(String role)
            throws Exception {

        long orderId = createReadyOrder();

        mockMvc.perform(
                patch("/orders/{orderId}/deliver", orderId)
                        .contentType("application/json")
                        .content("""
                            {"pin":"123456"}
                            """)
                        .header(
                                "Authorization",
                                bearer(role, EMPLOYEE_ID)
                        )
        ).andExpect(status().isForbidden());

        assertEquals("READY", orderStatus(orderId));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"pin\":null}",
            "{\"pin\":123456}",
            "{\"pin\":\"12345\"}",
            "{\"pin\":\"abcdef\"}"
    })
    void shouldRejectInvalidDeliveryRequest(String body)
            throws Exception {

        long orderId = createReadyOrder();

        mockMvc.perform(
                patch("/orders/{orderId}/deliver", orderId)
                        .contentType("application/json")
                        .content(body)
                        .header(
                                "Authorization",
                                bearer("EMPLOYEE", EMPLOYEE_ID)
                        )
        ).andExpect(status().isBadRequest());

        assertEquals("READY", orderStatus(orderId));
        assertEquals(0, failedPinAttempts(orderId));
    }

    @Test
    void shouldAllowNewOrderAfterDelivery()
            throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isNoContent());

        long newOrderId = createOrder();

        assertNotEquals(orderId, newOrderId);
        assertEquals("DELIVERED", orderStatus(orderId));
        assertEquals("PENDING", orderStatus(newOrderId));
    }

    @Test
    void shouldAllowOnlyOneConcurrentDelivery() throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Boolean> task = () -> {

            barrier.await(10, TimeUnit.SECONDS);

            try {

                return orderService.deliverOrder(
                        orderId,
                        EMPLOYEE_ID,
                        pin
                ) == DeliveryResult.DELIVERED;

            } catch (InvalidOrderStateException exception) {

                return false;
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {

            var first = executor.submit(task);
            var second = executor.submit(task);

            boolean firstResult = first.get(15, TimeUnit.SECONDS);
            boolean secondResult = second.get(15, TimeUnit.SECONDS);

            assertNotEquals(firstResult, secondResult);
        }

        assertEquals("DELIVERED", orderStatus(orderId));

        assertEquals(4L, eventCount(orderId));

        assertNull(pinHash(orderId));
    }

    @Test
    void shouldPreventWorkerFromUpdatingCancelledNotification()
            throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        Instant now = Instant.now().plusSeconds(1);

        var notification = notificationPersistencePort.claimNext(
                now,
                now.plusSeconds(90),
                5
        ).orElseThrow();

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isNoContent());

        assertFalse(
                notificationPersistencePort.markSent(
                        notification.notificationId(),
                        notification.leaseToken(),
                        "SM-test-message",
                        now
                )
        );

        assertFalse(
                notificationPersistencePort.markFailed(
                        notification.notificationId(),
                        notification.leaseToken(),
                        now.plusSeconds(30)
                )
        );

        assertEquals(
                "CANCELLED",
                jdbc.queryForObject("""
                    SELECT status FROM order_notifications
                    WHERE order_id = ?
                    """, String.class, orderId)
        );
    }

    @Test
    void shouldPreserveSentNotificationAfterDelivery()
            throws Exception {

        long orderId = createReadyOrder();

        String pin = getDeliveryPin(orderId);

        Instant now = Instant.now().plusSeconds(1);

        var notification = notificationPersistencePort.claimNext(
                now,
                now.plusSeconds(90),
                5
        ).orElseThrow();

        assertTrue(
                notificationPersistencePort.markSent(
                        notification.notificationId(),
                        notification.leaseToken(),
                        "SM-test-message",
                        now
                )
        );

        deliver(orderId, EMPLOYEE_ID, pin)
                .andExpect(status().isNoContent());

        assertEquals(
                "SENT",
                jdbc.queryForObject("""
                    SELECT status FROM order_notifications
                    WHERE order_id = ?
                    """, String.class, orderId)
        );

        assertEquals(
                "SM-test-message",
                jdbc.queryForObject("""
                    SELECT provider_message_id
                    FROM order_notifications
                    WHERE order_id = ?
                    """, String.class, orderId)
        );

        assertEquals("DELIVERED", orderStatus(orderId));

        assertNull(pinHash(orderId));
    }

    @Test
    void shouldCancelPendingOrderAndRegisterOutboxEvent()
            throws Exception {

        long orderId = createOrder();

        cancel(orderId, CUSTOMER_ID)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertEquals("CANCELLED", orderStatus(orderId));
        assertNull(assignedEmployee(orderId));
        assertNull(pinHash(orderId));

        assertEquals(2L, eventCount(orderId));
        assertEquals(0L, notificationCount(orderId));

        assertEquals(1L, count("""
            SELECT COUNT(*)
            FROM order_outbox
            WHERE order_id = ?
              AND previous_status = 'PENDING'
              AND new_status = 'CANCELLED'
            """, orderId));

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {"PENDING"},
            mode = EnumSource.Mode.EXCLUDE
    )
    void shouldRejectCancellationOutsidePendingState(
            OrderStatus orderState
    ) throws Exception {

        long orderId = createOrder();

        jdbc.update("""
            UPDATE orders
            SET status = ?
            WHERE id = ?
            """, orderState.name(), orderId);

        cancel(orderId, CUSTOMER_ID)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Lo sentimos, tu pedido ya está en preparación y no puede cancelarse"
                ));

        assertEquals(orderState.name(), orderStatus(orderId));
        assertEquals(1L, eventCount(orderId));
    }

    @Test
    void shouldRejectCancellationByAnotherCustomer()
            throws Exception {

        long orderId = createOrder();

        cancel(orderId, CUSTOMER_ID + 1)
                .andExpect(status().isNotFound());

        assertEquals("PENDING", orderStatus(orderId));
        assertEquals(1L, eventCount(orderId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "OWNER", "EMPLOYEE"})
    void shouldRequireCustomerRoleForCancellation(String role)
            throws Exception {

        long orderId = createOrder();

        mockMvc.perform(
                patch("/orders/{orderId}/cancel", orderId)
                        .header(
                                "Authorization",
                                bearer(role, CUSTOMER_ID)
                        )
        ).andExpect(status().isForbidden());

        assertEquals("PENDING", orderStatus(orderId));
    }

    @Test
    void shouldRejectCancellationWithoutAuthentication()
            throws Exception {

        long orderId = createOrder();

        mockMvc.perform(
                patch("/orders/{orderId}/cancel", orderId)
        ).andExpect(status().isUnauthorized());

        assertEquals("PENDING", orderStatus(orderId));
    }

    @Test
    void shouldAllowNewOrderAfterCancellation()
            throws Exception {

        long orderId = createOrder();

        cancel(orderId, CUSTOMER_ID)
                .andExpect(status().isNoContent());

        long newOrderId = createOrder();

        assertNotEquals(orderId, newOrderId);
        assertEquals("CANCELLED", orderStatus(orderId));
        assertEquals("PENDING", orderStatus(newOrderId));
    }

    @Test
    void shouldAllowOnlyOneConcurrentCancellationOrAssignment()
            throws Exception {

        long orderId = createOrder();

        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Boolean> cancelTask = () -> {

            barrier.await(10, TimeUnit.SECONDS);

            try {
                orderService.cancelOrder(orderId, CUSTOMER_ID);
                return true;
            } catch (InvalidOrderStateException exception) {
                return false;
            }
        };

        Callable<Boolean> assignTask = () -> {

            barrier.await(10, TimeUnit.SECONDS);

            try {
                orderService.assignOrder(orderId, EMPLOYEE_ID);
                return true;
            } catch (InvalidOrderStateException exception) {
                return false;
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {

            var cancellation = executor.submit(cancelTask);
            var assignment = executor.submit(assignTask);

            boolean cancelled = cancellation.get(15, TimeUnit.SECONDS);
            boolean assigned = assignment.get(15, TimeUnit.SECONDS);

            assertNotEquals(cancelled, assigned);

            if (cancelled) {
                assertEquals("CANCELLED", orderStatus(orderId));
                assertNull(assignedEmployee(orderId));
            } else {
                assertEquals("IN_PREPARATION", orderStatus(orderId));
                assertEquals(EMPLOYEE_ID, assignedEmployee(orderId));
            }
        }

        assertEquals(2L, eventCount(orderId));
        assertEquals(0L, notificationCount(orderId));
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private long createOrder() {

        return orderService.createOrder(
                CUSTOMER_ID,
                restaurantId,
                List.of(new OrderItem(dishId, 2))
        );
    }

    private long createPreparingOrder() {

        long orderId = createOrder();

        orderService.assignOrder(
                orderId,
                EMPLOYEE_ID
        );

        return orderId;
    }

    private ResultActions markReady(
            long orderId,
            long employeeId
    ) throws Exception {

        return mockMvc.perform(
                patch("/orders/{orderId}/ready", orderId)
                        .header(
                                "Authorization",
                                bearer("EMPLOYEE", employeeId)
                        )
        );
    }

    private ResultActions listOrders(
            long employeeId,
            String orderStatus
    ) throws Exception {

        return mockMvc.perform(
                        get("/orders")
                                .param("status", orderStatus)
                                .header(
                                        "Authorization",
                                        bearer("EMPLOYEE", employeeId)
                                )
                )
                .andExpect(status().isOk());
    }

    private String bearer(String role, long subject) {

        return "Bearer " + TestJwt.token(role, subject);
    }

    private String orderStatus(long orderId) {

        return jdbc.queryForObject("""
                SELECT status
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private Long assignedEmployee(long orderId) {

        return jdbc.queryForObject("""
                SELECT employee_id
                FROM orders
                WHERE id = ?
                """, Long.class, orderId);
    }

    private String pinHash(long orderId) {

        return jdbc.queryForObject("""
                SELECT delivery_pin_hash
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private long eventCount(long orderId) {

        return count("""
                SELECT COUNT(*)
                FROM order_outbox
                WHERE order_id = ?
                """, orderId);
    }

    private long notificationCount(long orderId) {

        return count("""
                SELECT COUNT(*)
                FROM order_notifications
                WHERE order_id = ?
                """, orderId);
    }

    private long count(String sql, Object... arguments) {

        return jdbc.queryForObject(
                sql,
                Long.class,
                arguments
        );
    }

    private void assertPreparingWithoutNotification(
            long orderId
    ) {

        assertEquals(
                "IN_PREPARATION",
                orderStatus(orderId)
        );

        assertEquals(
                EMPLOYEE_ID,
                assignedEmployee(orderId)
        );

        assertNull(pinHash(orderId));

        assertEquals(2L, eventCount(orderId));

        assertEquals(0L, notificationCount(orderId));

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    private long insertRestaurant(String nit) {

        jdbc.update("""
                INSERT INTO restaurants (
                    nit,
                    owner_id,
                    name,
                    address,
                    phone_number,
                    logo_url
                )
                VALUES (
                    ?,
                    9,
                    'Restaurant',
                    'Main Street',
                    '+573000000000',
                    'https://example.com/logo.png'
                )
                """, nit);

        return jdbc.queryForObject("""
                SELECT id
                FROM restaurants
                WHERE nit = ?
                """, Long.class, nit);
    }

    private long insertDish(
            String name,
            long restaurantId
    ) {

        jdbc.update("""
                INSERT INTO dishes (
                    name,
                    price,
                    description,
                    image_url,
                    restaurant_id,
                    category_id,
                    active
                )
                VALUES (
                    ?,
                    15000,
                    'Description',
                    'https://example.com/dish.png',
                    ?,
                    (
                        SELECT id
                        FROM categories
                        WHERE name = 'FAST_FOOD'
                    ),
                    1
                )
                """, name, restaurantId);

        return jdbc.queryForObject("""
                SELECT id
                FROM dishes
                WHERE name = ?
                  AND restaurant_id = ?
                """, Long.class, name, restaurantId);
    }

    private long createReadyOrder() {

        long orderId = createPreparingOrder();

        orderService.markOrderAsReady(orderId, EMPLOYEE_ID);

        return orderId;
    }

    private String getDeliveryPin(long orderId) {

        byte[] encryptedPin = jdbc.queryForObject("""
            SELECT encrypted_pin
            FROM order_notifications
            WHERE order_id = ?
            """, byte[].class, orderId);

        return deliveryPinPort.decrypt(orderId, encryptedPin);
    }

    private ResultActions deliver(
            long orderId,
            long employeeId,
            String pin
    ) throws Exception {

        return mockMvc.perform(
                patch("/orders/{orderId}/deliver", orderId)
                        .contentType("application/json")
                        .content(json.writeValueAsString(
                                java.util.Map.of("pin", pin)
                        ))
                        .header(
                                "Authorization",
                                bearer("EMPLOYEE", employeeId)
                        )
        );
    }

    private int failedPinAttempts(long orderId) {

        return jdbc.queryForObject("""
            SELECT delivery_pin_failed_attempts
            FROM orders
            WHERE id = ?
            """, Integer.class, orderId);
    }
}