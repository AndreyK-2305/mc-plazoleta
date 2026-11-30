package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.model.ClaimedOrderNotification;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;
import com.pragma.plazoleta.support.TestJwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.testcontainers.containers.MySQLContainer;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "services.users.url=http://127.0.0.1:1",
        "services.messaging.url=http://127.0.0.1:1",
        "orders.notifications.enabled=false"
})
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderNotificationPersistenceIntegrationTest {

    private static final long CUSTOMER_ID = 71L;

    private static final long EMPLOYEE_ID = 91L;

    private static final int MAX_ATTEMPTS = 5;

    private static final String PHONE_NUMBER =
            "3001234567";

    private static final String MESSAGE_SID =
            "SM0123456789abcdef0123456789abcdef";

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {

            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired
    private IOrderServicePort orderService;

    @Autowired
    private IOrderNotificationServicePort notificationService;

    @Autowired
    private IOrderNotificationPersistencePort notifications;

    @Autowired
    private IDeliveryPinPort deliveryPinPort;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private ICustomerContactPort customerContactPort;

    @MockitoBean
    private IMessagingServicePort messagingServicePort;

    private long restaurantId;

    private long dishId;

    @BeforeEach
    void prepareFixtures() {

        jdbc.update("DELETE FROM order_notifications");
        jdbc.update("DELETE FROM order_outbox");
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM restaurant_employees");
        jdbc.update("DELETE FROM dishes");
        jdbc.update("DELETE FROM restaurants");

        restaurantId = insertRestaurant();

        dishId = insertDish();

        jdbc.update("""
                INSERT INTO restaurant_employees (
                    restaurant_id,
                    employee_id
                )
                VALUES (?, ?)
                """,
                restaurantId,
                EMPLOYEE_ID
        );
    }

    // ==========================================
    // READY TRANSITION AND ATOMIC PERSISTENCE
    // ==========================================

    @Test
    void shouldPersistReadyOrderHashEventAndNotification() {

        long orderId = createPreparingOrder();

        var originalOrder = jdbc.queryForMap("""
                SELECT customer_id,
                       restaurant_id,
                       employee_id,
                       created_at
                FROM orders
                WHERE id = ?
                """, orderId);

        var originalItems = jdbc.queryForList("""
                SELECT *
                FROM order_items
                WHERE order_id = ?
                """, orderId);

        orderService.markOrderAsReady(
                orderId,
                EMPLOYEE_ID
        );

        assertEquals(
                "READY",
                orderStatus(orderId)
        );

        assertEquals(
                originalOrder,
                jdbc.queryForMap("""
                        SELECT customer_id,
                               restaurant_id,
                               employee_id,
                               created_at
                        FROM orders
                        WHERE id = ?
                        """, orderId)
        );

        assertEquals(
                originalItems,
                jdbc.queryForList("""
                        SELECT *
                        FROM order_items
                        WHERE order_id = ?
                        """, orderId)
        );

        String hash = pinHash(orderId);

        assertNotNull(hash);
        assertTrue(hash.matches("[0-9a-f]{64}"));

        byte[] encryptedPin = encryptedPin(orderId);

        assertNotNull(encryptedPin);
        assertEquals(34, encryptedPin.length);

        String pin = deliveryPinPort.decrypt(
                orderId,
                encryptedPin
        );

        assertTrue(pin.matches("[0-9]{6}"));

        assertEquals(
                hash,
                deliveryPinPort.hash(orderId, pin)
        );

        assertEquals(
                3L,
                eventCount(orderId)
        );

        var event = jdbc.queryForMap("""
                SELECT *
                FROM order_outbox
                WHERE order_id = ?
                  AND new_status = 'READY'
                """, orderId);

        assertEquals(
                "IN_PREPARATION",
                event.get("previous_status")
        );

        assertEquals(
                EMPLOYEE_ID,
                event.get("employee_id")
        );

        assertEquals(
                CUSTOMER_ID,
                event.get("customer_id")
        );

        assertEquals(
                restaurantId,
                event.get("restaurant_id")
        );

        assertNull(event.get("published_at"));

        assertEquals(
                1L,
                notificationCount(orderId)
        );

        var notification = jdbc.queryForMap("""
                SELECT *
                FROM order_notifications
                WHERE order_id = ?
                """, orderId);

        assertEquals(
                "PENDING",
                notification.get("status")
        );

        assertEquals(
                0,
                notification.get("attempts")
        );

        assertEquals(
                notification.get("created_at"),
                notification.get("next_attempt_at")
        );

        assertEquals(
                event.get("occurred_at"),
                notification.get("created_at")
        );

        assertNull(notification.get("lease_token"));
        assertNull(notification.get("lease_until"));
        assertNull(notification.get("sent_at"));
        assertNull(notification.get("provider_message_id"));

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldAllowOnlyOneConcurrentReadyTransition()
            throws Exception {

        long orderId = createPreparingOrder();

        List<Boolean> results = runConcurrently(
                () -> markReadyAndReturnResult(orderId),
                () -> markReadyAndReturnResult(orderId)
        );

        assertEquals(
                1L,
                results.stream()
                        .filter(Boolean::booleanValue)
                        .count()
        );

        assertEquals(
                "READY",
                orderStatus(orderId)
        );

        assertEquals(
                3L,
                eventCount(orderId)
        );

        assertEquals(
                1L,
                notificationCount(orderId)
        );

        String hash = pinHash(orderId);

        String pin = deliveryPinPort.decrypt(
                orderId,
                encryptedPin(orderId)
        );

        assertEquals(
                hash,
                deliveryPinPort.hash(orderId, pin)
        );
    }

    @Test
    void shouldPreserveExistingPinWhenReadyOperationIsRepeated() {

        long orderId = createReadyOrder();

        String originalHash = pinHash(orderId);

        byte[] originalEncryptedPin =
                encryptedPin(orderId);

        UUID originalNotificationId =
                notificationId(orderId);

        assertThrows(
                InvalidOrderStateException.class,
                () -> orderService.markOrderAsReady(
                        orderId,
                        EMPLOYEE_ID
                )
        );

        assertEquals(
                originalHash,
                pinHash(orderId)
        );

        assertArrayEquals(
                originalEncryptedPin,
                encryptedPin(orderId)
        );

        assertEquals(
                originalNotificationId,
                notificationId(orderId)
        );

        assertEquals(3L, eventCount(orderId));
        assertEquals(1L, notificationCount(orderId));
    }

    // ==========================================
    // TRANSACTIONAL ROLLBACK
    // ==========================================

    @Test
    void shouldRollbackReadyTransitionWhenOutboxInsertFails() {

        long orderId = createPreparingOrder();

        jdbc.execute("""
                ALTER TABLE order_outbox
                ADD CONSTRAINT chk_test_ready_outbox
                CHECK (new_status <> 'READY')
                """);

        try {

            RuntimeException failure = assertThrows(
                    RuntimeException.class,
                    () -> orderService.markOrderAsReady(
                            orderId,
                            EMPLOYEE_ID
                    )
            );

            Throwable cause =
                    NestedExceptionUtils
                            .getMostSpecificCause(failure);

            assertTrue(
                    cause.getMessage()
                            .contains("chk_test_ready_outbox")
            );

            assertPreparingWithoutNotification(orderId);

        } finally {

            jdbc.execute("""
                    ALTER TABLE order_outbox
                    DROP CHECK chk_test_ready_outbox
                    """);
        }

        orderService.markOrderAsReady(
                orderId,
                EMPLOYEE_ID
        );

        assertEquals("READY", orderStatus(orderId));
        assertEquals(3L, eventCount(orderId));
        assertEquals(1L, notificationCount(orderId));
    }

    @Test
    void shouldRollbackReadyTransitionWhenNotificationInsertFails() {

        long orderId = createPreparingOrder();

        jdbc.execute("""
                ALTER TABLE order_notifications
                ADD CONSTRAINT chk_test_notification_insert
                CHECK (attempts > 0)
                """);

        try {

            RuntimeException failure = assertThrows(
                    RuntimeException.class,
                    () -> orderService.markOrderAsReady(
                            orderId,
                            EMPLOYEE_ID
                    )
            );

            Throwable cause =
                    NestedExceptionUtils
                            .getMostSpecificCause(failure);

            assertTrue(
                    cause.getMessage()
                            .contains("chk_test_notification_insert")
            );

            assertPreparingWithoutNotification(orderId);

        } finally {

            jdbc.execute("""
                    ALTER TABLE order_notifications
                    DROP CHECK chk_test_notification_insert
                    """);
        }

        orderService.markOrderAsReady(
                orderId,
                EMPLOYEE_ID
        );

        assertEquals("READY", orderStatus(orderId));
        assertEquals(3L, eventCount(orderId));
        assertEquals(1L, notificationCount(orderId));
    }

    // ==========================================
    // NOTIFICATION CLAIMS
    // ==========================================

    @Test
    void shouldReturnEmptyWhenNoNotificationsExist() {

        Instant now = currentTime();

        assertTrue(
                notifications.claimNext(
                        now,
                        now.plusSeconds(90),
                        MAX_ATTEMPTS
                ).isEmpty()
        );
    }

    @Test
    void shouldClaimNotificationAndCommitLease() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification claimed = claim(now);

        assertEquals(
                notificationId(orderId),
                claimed.notificationId()
        );

        assertEquals(
                orderId,
                claimed.orderId()
        );

        assertEquals(
                CUSTOMER_ID,
                claimed.customerId()
        );

        assertEquals(
                1,
                claimed.attempts()
        );

        assertNotNull(claimed.leaseToken());

        assertArrayEquals(
                encryptedPin(orderId),
                claimed.encryptedPin()
        );

        assertEquals(
                "PROCESSING",
                notificationStatus(orderId)
        );

        assertEquals(
                claimed.leaseToken(),
                storedLeaseToken(orderId)
        );

        assertEquals(
                now.plusSeconds(90),
                notificationTime(orderId, "lease_until")
        );

        assertEquals(1, attempts(orderId));

        assertNull(
                notificationTime(orderId, "next_attempt_at")
        );

        assertFalse(
                TransactionSynchronizationManager
                        .isActualTransactionActive()
        );
    }

    @Test
    void shouldNotClaimNotificationWithActiveLease() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification first = claim(now);

        Optional<ClaimedOrderNotification> second =
                notifications.claimNext(
                        now.plusSeconds(1),
                        now.plusSeconds(91),
                        MAX_ATTEMPTS
                );

        assertTrue(second.isEmpty());

        assertEquals(
                first.leaseToken(),
                storedLeaseToken(orderId)
        );

        assertEquals(1, attempts(orderId));
    }

    @Test
    void shouldAllowOnlyOneConcurrentClaimForSameNotification()
            throws Exception {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        List<Optional<ClaimedOrderNotification>> results =
                runConcurrently(
                        () -> notifications.claimNext(
                                now,
                                now.plusSeconds(90),
                                MAX_ATTEMPTS
                        ),
                        () -> notifications.claimNext(
                                now,
                                now.plusSeconds(90),
                                MAX_ATTEMPTS
                        )
                );

        assertEquals(
                1L,
                results.stream()
                        .filter(Optional::isPresent)
                        .count()
        );

        assertEquals(
                "PROCESSING",
                notificationStatus(orderId)
        );

        assertEquals(1, attempts(orderId));
    }

    @Test
    void shouldRecoverExpiredLeaseWithNewTokenAndSamePin() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification first =
                claim(now);

        ClaimedOrderNotification recovered =
                claim(now.plusSeconds(91));

        assertEquals(
                first.notificationId(),
                recovered.notificationId()
        );

        assertNotEquals(
                first.leaseToken(),
                recovered.leaseToken()
        );

        assertArrayEquals(
                first.encryptedPin(),
                recovered.encryptedPin()
        );

        assertEquals(2, recovered.attempts());
        assertEquals(2, attempts(orderId));

        assertEquals(
                recovered.leaseToken(),
                storedLeaseToken(orderId)
        );
    }

    // ==========================================
    // FENCING TOKEN
    // ==========================================

    @Test
    void shouldRejectCompletionFromPreviousLeaseOwner() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification first =
                claim(now);

        ClaimedOrderNotification current =
                claim(now.plusSeconds(91));

        boolean accepted = notifications.markSent(
                first.notificationId(),
                first.leaseToken(),
                MESSAGE_SID,
                now.plusSeconds(92)
        );

        assertFalse(accepted);

        assertEquals(
                "PROCESSING",
                notificationStatus(orderId)
        );

        assertEquals(
                current.leaseToken(),
                storedLeaseToken(orderId)
        );

        assertNotNull(encryptedPin(orderId));

        assertTrue(
                notifications.markSent(
                        current.notificationId(),
                        current.leaseToken(),
                        MESSAGE_SID,
                        now.plusSeconds(93)
                )
        );

        assertEquals(
                "SENT",
                notificationStatus(orderId)
        );
    }

    @Test
    void shouldRejectFailureUpdateFromPreviousLeaseOwner() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification first =
                claim(now);

        ClaimedOrderNotification current =
                claim(now.plusSeconds(91));

        assertFalse(
                notifications.markFailed(
                        first.notificationId(),
                        first.leaseToken(),
                        null
                )
        );

        assertEquals(
                "PROCESSING",
                notificationStatus(orderId)
        );

        assertEquals(
                current.leaseToken(),
                storedLeaseToken(orderId)
        );

        assertEquals(2, attempts(orderId));
    }

    // ==========================================
    // NOTIFICATION COMPLETION
    // ==========================================

    @Test
    void shouldMarkNotificationAsSentAndEraseEncryptedPin() {

        long orderId = createReadyOrder();

        String originalHash = pinHash(orderId);

        Instant now = dueTime();

        ClaimedOrderNotification claimed =
                claim(now);

        Instant sentAt = now.plusSeconds(5);

        assertTrue(
                notifications.markSent(
                        claimed.notificationId(),
                        claimed.leaseToken(),
                        MESSAGE_SID,
                        sentAt
                )
        );

        assertEquals(
                "SENT",
                notificationStatus(orderId)
        );

        assertNull(encryptedPin(orderId));

        assertNull(storedLeaseToken(orderId));

        assertNull(
                notificationTime(orderId, "lease_until")
        );

        assertNull(
                notificationTime(orderId, "next_attempt_at")
        );

        assertEquals(
                sentAt,
                notificationTime(orderId, "sent_at")
        );

        assertEquals(
                MESSAGE_SID,
                jdbc.queryForObject("""
                        SELECT provider_message_id
                        FROM order_notifications
                        WHERE order_id = ?
                        """, String.class, orderId)
        );

        assertEquals(
                originalHash,
                pinHash(orderId)
        );

        assertEquals("READY", orderStatus(orderId));

        assertTrue(
                notifications.claimNext(
                        now.plusSeconds(180),
                        now.plusSeconds(270),
                        MAX_ATTEMPTS
                ).isEmpty()
        );

        assertFalse(
                notifications.markSent(
                        claimed.notificationId(),
                        claimed.leaseToken(),
                        MESSAGE_SID,
                        sentAt
                )
        );
    }

    @Test
    void shouldScheduleRetryAndPreserveEncryptedPin() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification first =
                claim(now);

        Instant nextAttemptAt =
                now.plusSeconds(30);

        assertTrue(
                notifications.markFailed(
                        first.notificationId(),
                        first.leaseToken(),
                        nextAttemptAt
                )
        );

        assertEquals(
                "PENDING",
                notificationStatus(orderId)
        );

        assertNull(storedLeaseToken(orderId));

        assertNull(
                notificationTime(orderId, "lease_until")
        );

        assertEquals(
                nextAttemptAt,
                notificationTime(orderId, "next_attempt_at")
        );

        assertArrayEquals(
                first.encryptedPin(),
                encryptedPin(orderId)
        );

        assertEquals(1, attempts(orderId));

        assertTrue(
                notifications.claimNext(
                        now.plusSeconds(29),
                        now.plusSeconds(119),
                        MAX_ATTEMPTS
                ).isEmpty()
        );

        ClaimedOrderNotification second =
                claim(nextAttemptAt);

        assertEquals(2, second.attempts());

        assertEquals(
                first.notificationId(),
                second.notificationId()
        );

        assertArrayEquals(
                first.encryptedPin(),
                second.encryptedPin()
        );
    }

    @Test
    void shouldPermanentlyFailNotificationWithoutSchedulingRetry() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        ClaimedOrderNotification claimed =
                claim(now);

        assertTrue(
                notifications.markFailed(
                        claimed.notificationId(),
                        claimed.leaseToken(),
                        null
                )
        );

        assertEquals(
                "FAILED",
                notificationStatus(orderId)
        );

        assertNull(storedLeaseToken(orderId));

        assertNull(
                notificationTime(orderId, "lease_until")
        );

        assertNull(
                notificationTime(orderId, "next_attempt_at")
        );

        assertArrayEquals(
                claimed.encryptedPin(),
                encryptedPin(orderId)
        );

        assertTrue(
                notifications.claimNext(
                        now.plusSeconds(3600),
                        now.plusSeconds(3690),
                        MAX_ATTEMPTS
                ).isEmpty()
        );
    }

    @Test
    void shouldFailExpiredNotificationAfterMaximumAttempts() {

        long orderId = createReadyOrder();

        Instant now = dueTime();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            ClaimedOrderNotification claimed =
                    claim(now);

            assertEquals(
                    attempt,
                    claimed.attempts()
            );

            now = now.plusSeconds(91);
        }

        assertTrue(
                notifications.claimNext(
                        now,
                        now.plusSeconds(90),
                        MAX_ATTEMPTS
                ).isEmpty()
        );

        assertEquals(
                "FAILED",
                notificationStatus(orderId)
        );

        assertEquals(
                MAX_ATTEMPTS,
                attempts(orderId)
        );

        assertNull(storedLeaseToken(orderId));

        assertNull(
                notificationTime(orderId, "lease_until")
        );
    }

    // ==========================================
    // REAL WORKER AND TRANSACTION BOUNDARIES
    // ==========================================

    @Test
    void shouldProcessNotificationOutsideDatabaseTransaction() {

        long orderId = createReadyOrder();

        UUID notificationId =
                notificationId(orderId);

        String pin = deliveryPinPort.decrypt(
                orderId,
                encryptedPin(orderId)
        );

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenAnswer(invocation -> {

                    assertFalse(
                            TransactionSynchronizationManager
                                    .isActualTransactionActive()
                    );

                    assertEquals(
                            "PROCESSING",
                            notificationStatus(orderId)
                    );

                    assertNotNull(storedLeaseToken(orderId));

                    return PHONE_NUMBER;
                });

        when(messagingServicePort.sendOrderReady(
                notificationId,
                orderId,
                PHONE_NUMBER,
                pin
        )).thenAnswer(invocation -> {

            assertFalse(
                    TransactionSynchronizationManager
                            .isActualTransactionActive()
            );

            assertEquals(
                    "PROCESSING",
                    notificationStatus(orderId)
            );

            return MESSAGE_SID;
        });

        notificationService.processNext();

        assertEquals(
                "SENT",
                notificationStatus(orderId)
        );

        assertNull(encryptedPin(orderId));

        assertEquals(
                deliveryPinPort.hash(orderId, pin),
                pinHash(orderId)
        );

        verify(customerContactPort)
                .getCustomerPhoneNumber(CUSTOMER_ID);

        verify(messagingServicePort)
                .sendOrderReady(
                        notificationId,
                        orderId,
                        PHONE_NUMBER,
                        pin
                );

        verifyNoMoreInteractions(
                customerContactPort,
                messagingServicePort
        );

        notificationService.processNext();

        verifyNoMoreInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private long createPreparingOrder() {

        Long orderId = orderService.createOrder(
                CUSTOMER_ID,
                restaurantId,
                List.of(new OrderItem(dishId, 2))
        );

        orderService.assignOrder(
                orderId,
                EMPLOYEE_ID
        );

        return orderId;
    }

    private long createReadyOrder() {

        long orderId = createPreparingOrder();

        orderService.markOrderAsReady(
                orderId,
                EMPLOYEE_ID
        );

        return orderId;
    }

    private boolean markReadyAndReturnResult(long orderId) {

        try {

            orderService.markOrderAsReady(
                    orderId,
                    EMPLOYEE_ID
            );

            return true;

        } catch (InvalidOrderStateException exception) {

            return false;
        }
    }

    private ClaimedOrderNotification claim(Instant now) {

        return notifications.claimNext(
                now,
                now.plusSeconds(90),
                MAX_ATTEMPTS
        ).orElseThrow();
    }

    private Instant currentTime() {

        return Instant.now()
                .truncatedTo(ChronoUnit.MICROS);
    }

    private Instant dueTime() {

        return currentTime().plusSeconds(1);
    }

    private String orderStatus(long orderId) {

        return jdbc.queryForObject("""
                SELECT status
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private String pinHash(long orderId) {

        return jdbc.queryForObject("""
                SELECT delivery_pin_hash
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private byte[] encryptedPin(long orderId) {

        return jdbc.queryForObject("""
                SELECT encrypted_pin
                FROM order_notifications
                WHERE order_id = ?
                """, byte[].class, orderId);
    }

    private long eventCount(long orderId) {

        return jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM order_outbox
                WHERE order_id = ?
                """, Long.class, orderId);
    }

    private long notificationCount(long orderId) {

        return jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM order_notifications
                WHERE order_id = ?
                """, Long.class, orderId);
    }

    private UUID notificationId(long orderId) {

        String value = jdbc.queryForObject("""
                SELECT notification_id
                FROM order_notifications
                WHERE order_id = ?
                """, String.class, orderId);

        return UUID.fromString(value);
    }

    private String notificationStatus(long orderId) {

        return jdbc.queryForObject("""
                SELECT status
                FROM order_notifications
                WHERE order_id = ?
                """, String.class, orderId);
    }

    private UUID storedLeaseToken(long orderId) {

        String value = jdbc.queryForObject("""
                SELECT lease_token
                FROM order_notifications
                WHERE order_id = ?
                """, String.class, orderId);

        return value == null
                ? null
                : UUID.fromString(value);
    }

    private int attempts(long orderId) {

        return jdbc.queryForObject("""
                SELECT attempts
                FROM order_notifications
                WHERE order_id = ?
                """, Integer.class, orderId);
    }

    private Instant notificationTime(
            long orderId,
            String column
    ) {

        LocalDateTime value = jdbc.queryForObject(
                "SELECT " + column
                        + " FROM order_notifications WHERE order_id = ?",
                LocalDateTime.class,
                orderId
        );

        return value == null
                ? null
                : value.toInstant(ZoneOffset.UTC);
    }

    private void assertPreparingWithoutNotification(
            long orderId
    ) {

        assertEquals(
                "IN_PREPARATION",
                orderStatus(orderId)
        );

        assertNull(pinHash(orderId));

        assertEquals(2L, eventCount(orderId));

        assertEquals(0L, notificationCount(orderId));

        assertEquals(
                EMPLOYEE_ID,
                jdbc.queryForObject("""
                        SELECT employee_id
                        FROM orders
                        WHERE id = ?
                        """, Long.class, orderId)
        );
    }

    private <T> List<T> runConcurrently(
            Callable<T> first,
            Callable<T> second
    ) throws Exception {

        CountDownLatch ready = new CountDownLatch(2);

        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {

            var firstFuture = executor.submit(() -> {

                ready.countDown();

                assertTrue(
                        start.await(10, TimeUnit.SECONDS)
                );

                return first.call();
            });

            var secondFuture = executor.submit(() -> {

                ready.countDown();

                assertTrue(
                        start.await(10, TimeUnit.SECONDS)
                );

                return second.call();
            });

            boolean bothReady =
                    ready.await(10, TimeUnit.SECONDS);

            start.countDown();

            assertTrue(bothReady);

            return List.of(
                    firstFuture.get(20, TimeUnit.SECONDS),
                    secondFuture.get(20, TimeUnit.SECONDS)
            );
        }
    }

    private long insertRestaurant() {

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
                    '101',
                    9,
                    'Restaurant',
                    'Main Street',
                    '+573000000000',
                    'https://example.com/logo.png'
                )
                """);

        return jdbc.queryForObject("""
                SELECT id
                FROM restaurants
                WHERE nit = '101'
                """, Long.class);
    }

    private long insertDish() {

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
                    'Burger',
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
                """, restaurantId);

        return jdbc.queryForObject("""
                SELECT id
                FROM dishes
                WHERE name = 'Burger'
                  AND restaurant_id = ?
                """, Long.class, restaurantId);
    }
}