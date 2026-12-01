package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.application.handler.IDishHandler;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.exception.InactiveDishException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort;
import java.time.Duration;
import com.pragma.plazoleta.domain.usecase.OrderUseCase;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {"spring.datasource.password=", "services.users.url=http://127.0.0.1:1"})
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class OrderPersistenceIntegrationTest {

    private static final long CUSTOMER_ID = 71L;
    private static final long OWNER_ID = 9L;
    private static final Instant CREATED_AT = Instant.parse("2026-11-29T12:30:45.123456789Z");
    private static final LocalDateTime CREATED_AT_UTC =
            LocalDateTime.ofInstant(CREATED_AT.truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
    private static final String INSERT_ITEM = "INSERT INTO order_items (order_id, dish_id, quantity) VALUES (?, ?, ?)";

    @TestConfiguration(proxyBeanMethods = false)
    static class FixturesConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }

        @Bean
        @Primary
        Clock fixedOrderClock() {
            return Clock.fixed(CREATED_AT, ZoneOffset.UTC);
        }
    }

    @Autowired private IOrderServicePort orderService;
    @Autowired private IDishHandler dishHandler;
    @Autowired private IDishPersistencePort dishPersistence;
    @Autowired private ApplicationContext context;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ITraceabilityPublicationPort traceabilityOutbox;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoSpyBean private OrderJpaAdapter orderPersistence;

    private long restaurantId;
    private long otherRestaurantId;
    private long firstDishId;
    private long secondDishId;
    private long otherDishId;

    @BeforeEach
    void prepareFixtures() {
        jdbc.update("DELETE FROM order_traceability_outbox");
        jdbc.update("DELETE FROM order_outbox");
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM dishes");
        jdbc.update("DELETE FROM restaurants");
        restaurantId = insertRestaurant("101");
        otherRestaurantId = insertRestaurant("102");
        firstDishId = insertDish("Burger", restaurantId);
        secondDishId = insertDish("Fries", restaurantId);
        otherDishId = insertDish("Salad", otherRestaurantId);
    }

    @Test
    void shouldMigrateAnEmptyDatabaseAndExposeOnlyTheTransactionalEntryPoint() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7"), jdbc.queryForList("""
                SELECT version FROM flyway_schema_history WHERE type = 'SQL' AND success ORDER BY installed_rank
                """, String.class));
        assertTrue(AopUtils.isAopProxy(orderService));
        assertTrue(context.getBeansOfType(OrderUseCase.class).isEmpty());
        List<Long> ids = List.of(firstDishId);
        assertThrows(IllegalTransactionStateException.class, () -> dishPersistence.findAllByIds(ids));
    }

    @Test
    void shouldPersistAggregateAndOneInitialEventWithTheSameUtcMicroseconds() {
        long orderId = createOrder(CUSTOMER_ID, restaurantId, firstDishId);
        assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(firstDishId, 2)));

        long multiDishOrderId = orderService.createOrder(CUSTOMER_ID + 1, restaurantId,
                List.of(new OrderItem(secondDishId, 5), new OrderItem(firstDishId, 2)));
        assertInitialOrder(multiDishOrderId, CUSTOMER_ID + 1, restaurantId,
                List.of(new OrderItem(firstDishId, 2), new OrderItem(secondDishId, 5)));
        assertEquals(2L, count("SELECT COUNT(*) FROM order_outbox"));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "IN_PREPARATION", "READY"})
    void shouldRejectAnyActiveOrderEvenWhenItBelongsToAnotherRestaurant(OrderStatus status) {
        insertOrderHeader(CUSTOMER_ID, otherRestaurantId, status.name());

        assertThrows(ActiveOrderAlreadyExistsException.class, () -> createOrder(CUSTOMER_ID, restaurantId, firstDishId));

        assertEquals(1L, count("SELECT COUNT(*) FROM orders WHERE active_customer_id = ?", CUSTOMER_ID));
        assertEquals(0L, count("SELECT COUNT(*) FROM order_items"));
        assertEquals(0L, count("SELECT COUNT(*) FROM order_outbox"));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CANCELLED", "DELIVERED"})
    void shouldAcceptNewOrderAndKeepTerminalHistory(OrderStatus status) {
        insertOrderHeader(CUSTOMER_ID, otherRestaurantId, status.name());
        insertOrderHeader(CUSTOMER_ID, otherRestaurantId, status.name());

        long orderId = createOrder(CUSTOMER_ID, restaurantId, firstDishId);

        assertEquals(3L, count("SELECT COUNT(*) FROM orders WHERE customer_id = ?", CUSTOMER_ID));
        assertEquals(2L, count("SELECT COUNT(*) FROM orders WHERE customer_id = ? AND active_customer_id IS NULL",
                CUSTOMER_ID));
        assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(firstDishId, 2)));
    }

    @Test
    void shouldUseGlobalDatabaseUniquenessForConcurrentOrdersFromDifferentRestaurants() throws Exception {
        CountDownLatch checked = new CountDownLatch(2);
        CountDownLatch continueAfterCheck = new CountDownLatch(1);
        gateAfterActiveOrderCheck(checked, continueAfterCheck);

        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var first = executor.submit(() -> createOrConflict(CUSTOMER_ID, restaurantId, firstDishId));
                var second = executor.submit(() -> createOrConflict(CUSTOMER_ID, otherRestaurantId, otherDishId));
                await(checked);
                continueAfterCheck.countDown();

                long successCount = Stream.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS))
                        .filter(Boolean::booleanValue).count();
                assertEquals(1L, successCount);
            } finally {
                continueAfterCheck.countDown();
            }
        }

        verify(orderPersistence, times(2)).saveOrder(any(Order.class));
        assertEquals(1L, count("SELECT COUNT(*) FROM orders WHERE active_customer_id = ?", CUSTOMER_ID));
        assertEquals(1L, count("SELECT COUNT(*) FROM orders"));
        assertEquals(1L, count("SELECT COUNT(*) FROM order_items"));
        assertEquals(1L, count("SELECT COUNT(*) FROM order_outbox"));
        assertEquals(1L, count("""
                SELECT COUNT(*) FROM order_outbox e JOIN orders o ON o.id = e.order_id
                WHERE e.customer_id = o.customer_id AND e.restaurant_id = o.restaurant_id
                """));
    }

    @Test
    void shouldAllowDifferentCustomersToOrderConcurrentlyEvenWhenTheyShareADish() throws Exception {
        CountDownLatch checked = new CountDownLatch(2);
        CountDownLatch continueAfterCheck = new CountDownLatch(1);
        gateAfterActiveOrderCheck(checked, continueAfterCheck);

        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var first = executor.submit(() -> createOrder(CUSTOMER_ID, restaurantId, firstDishId));
                var second = executor.submit(() -> createOrder(CUSTOMER_ID + 1, restaurantId, firstDishId));
                await(checked);
                continueAfterCheck.countDown();

                assertInitialOrder(first.get(20, TimeUnit.SECONDS), CUSTOMER_ID, restaurantId,
                        List.of(new OrderItem(firstDishId, 2)));
                assertInitialOrder(second.get(20, TimeUnit.SECONDS), CUSTOMER_ID + 1, restaurantId,
                        List.of(new OrderItem(firstDishId, 2)));
            } finally {
                continueAfterCheck.countDown();
            }
        }

        assertEquals(2L, count("SELECT COUNT(*) FROM order_items"));
        assertEquals(2L, count("SELECT COUNT(*) FROM order_outbox"));
    }

    @Test
    void shouldHoldDishLockUntilOrderCommitsAndThenAllowStatusChange() throws Exception {
        CountDownLatch readyToSave = new CountDownLatch(1);
        CountDownLatch allowSave = new CountDownLatch(1);
        OrderJpaAdapter adapterTarget = AopTestUtils.getUltimateTargetObject(orderPersistence);
        doAnswer(invocation -> {
            readyToSave.countDown();
            await(allowSave);
            return invocation.callRealMethod();
        }).when(adapterTarget).saveOrder(any(Order.class));

        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var creation = executor.submit(() -> createOrder(CUSTOMER_ID, restaurantId, firstDishId));
                await(readyToSave);

                TransactionTemplate lockProbe = new TransactionTemplate(transactionManager);
                assertMysqlError(3572, () -> lockProbe.execute(transaction -> jdbc.queryForObject(
                        "SELECT id FROM dishes WHERE id = ? FOR UPDATE NOWAIT", Long.class, firstDishId)));
                CountDownLatch disabling = new CountDownLatch(1);
                var disable = executor.submit(() -> {
                    disabling.countDown();
                    dishHandler.updateDishStatus(firstDishId, false, OWNER_ID);
                });
                await(disabling);
                assertThrows(TimeoutException.class, () -> disable.get(250, TimeUnit.MILLISECONDS));

                allowSave.countDown();
                long orderId = creation.get(20, TimeUnit.SECONDS);
                disable.get(20, TimeUnit.SECONDS);
                assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(firstDishId, 2)));
            } finally {
                allowSave.countDown();
            }
        }

        assertEquals(0L, count("SELECT COUNT(*) FROM dishes WHERE id = ? AND active = 1", firstDishId));
        long anotherCustomer = CUSTOMER_ID + 1;
        assertThrows(InactiveDishException.class, () -> createOrder(anotherCustomer, restaurantId, firstDishId));
        assertEquals(1L, count("SELECT COUNT(*) FROM orders"));
        assertEquals(1L, count("SELECT COUNT(*) FROM order_outbox"));
    }

    @Test
    void shouldEnforceForeignKeysAndPositiveUniqueItemsInMySql() {
        long orderId = createOrder(CUSTOMER_ID, restaurantId, firstDishId);

        assertMysqlError(1452, () -> insertOrderHeader(CUSTOMER_ID + 1, Long.MAX_VALUE, "PENDING"));
        assertMysqlError(1452, () -> jdbc.update(INSERT_ITEM, Long.MAX_VALUE, firstDishId, 1));
        assertMysqlError(1452, () -> jdbc.update(INSERT_ITEM, orderId, Long.MAX_VALUE, 1));
        assertMysqlError(3819, () -> jdbc.update(INSERT_ITEM, orderId, secondDishId, 0));
        assertMysqlError(1062, () -> jdbc.update(INSERT_ITEM, orderId, firstDishId, 1));
        assertMysqlError(3819, () -> insertOrderHeader(CUSTOMER_ID + 1, restaurantId, "pending"));

        assertInitialOrder(orderId, CUSTOMER_ID, restaurantId, List.of(new OrderItem(firstDishId, 2)));
        assertEquals(1L, count("SELECT COUNT(*) FROM orders"));
        assertEquals(1L, count("SELECT COUNT(*) FROM order_items"));
        assertEquals(1L, count("SELECT COUNT(*) FROM order_outbox"));
    }

    @Test
    void shouldRollBackOrderAndItemsAfterSecondItemFailsInMySql() {
        List<OrderItem> items = List.of(new OrderItem(firstDishId, 2), new OrderItem(secondDishId, 9));
        jdbc.execute("ALTER TABLE order_items ADD CONSTRAINT chk_test_order_item CHECK (quantity <> 9)");
        try {
            SQLException failure = assertMysqlError(3819, () -> orderService.createOrder(CUSTOMER_ID, restaurantId, items));
            assertTrue(failure.getMessage().contains("chk_test_order_item"));
            assertNoOrderRows();
        } finally {
            jdbc.execute("ALTER TABLE order_items DROP CHECK chk_test_order_item");
        }

        long retry = orderService.createOrder(CUSTOMER_ID, restaurantId, items);
        assertInitialOrder(retry, CUSTOMER_ID, restaurantId, items);
    }

    @Test
    void shouldRollBackOrderAndItsItemsWhenOutboxInsertFailsInMySql() {
        List<OrderItem> items = List.of(new OrderItem(firstDishId, 2), new OrderItem(secondDishId, 5));
        jdbc.execute("ALTER TABLE order_outbox ADD CONSTRAINT chk_test_outbox_event CHECK (new_status <> 'PENDING')");
        try {
            SQLException failure = assertMysqlError(3819, () -> orderService.createOrder(CUSTOMER_ID, restaurantId, items));
            assertTrue(failure.getMessage().contains("chk_test_outbox_event"));
            assertNoOrderRows();
        } finally {
            jdbc.execute("ALTER TABLE order_outbox DROP CHECK chk_test_outbox_event");
        }

        long retry = orderService.createOrder(CUSTOMER_ID, restaurantId, items);
        assertInitialOrder(retry, CUSTOMER_ID, restaurantId, items);
    }

    private void gateAfterActiveOrderCheck(CountDownLatch checked, CountDownLatch continueAfterCheck) {
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertFalse(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            boolean active = (Boolean) invocation.callRealMethod();
            assertFalse(active);
            checked.countDown();
            await(continueAfterCheck);
            return active;
        }).when(orderPersistence).existsActiveOrderByCustomerId(anyLong());
    }

    private boolean createOrConflict(long customer, long restaurant, long dish) {
        try {
            createOrder(customer, restaurant, dish);
            return true;
        } catch (ActiveOrderAlreadyExistsException exception) {
            return false;
        }
    }

    @Test
    void outboxFailureRollsBackOrderAndNotification() {
        jdbc.execute("""
                ALTER TABLE order_traceability_outbox ADD CONSTRAINT reject_traceability
                CHECK (attempts > 0)
                """);
        try {
            assertThrows(DataAccessException.class, () -> createOrder(CUSTOMER_ID, restaurantId, firstDishId));
            assertEquals(0L, count("SELECT COUNT(*) FROM orders"));
            assertEquals(0L, count("SELECT COUNT(*) FROM order_outbox"));
            assertEquals(0L, count("SELECT COUNT(*) FROM order_traceability_outbox"));
        } finally {
            jdbc.execute("ALTER TABLE order_traceability_outbox DROP CHECK reject_traceability");
        }
    }

    @Test
    void expiredClaimPreservesPayloadAndFencesPreviousWorker() throws Exception {
        long orderId = createOrder(CUSTOMER_ID, restaurantId, firstDishId);
        var first = claimWhileAnotherWorkerPolls();
        assertEquals(orderId, first.event().orderId());
        assertEquals(CREATED_AT, first.event().occurredAt());
        assertTrue(traceabilityOutbox.claim(Duration.ofMinutes(1), 3).isEmpty());
        assertTrue(traceabilityOutbox.saveEmails(first, "customer@example.com", null));

        jdbc.update("UPDATE order_traceability_outbox SET lease_until = 0 WHERE event_id = ?", first.event().eventId());
        var second = traceabilityOutbox.claim(Duration.ofMinutes(1), 3).orElseThrow();
        assertEquals(2, second.attempt());
        assertEquals(first.event().eventId(), second.event().eventId());
        assertEquals("customer@example.com", second.event().customerEmail());
        traceabilityOutbox.complete(first);
        assertEquals(1L, count("SELECT COUNT(*) FROM order_traceability_outbox WHERE status = 'PROCESSING'"));
        traceabilityOutbox.complete(second);
        assertEquals(1L, count("SELECT COUNT(*) FROM order_traceability_outbox WHERE status = 'PROCESSED'"));
    }

    private ITraceabilityPublicationPort.Claim claimWhileAnotherWorkerPolls() throws Exception {
        CountDownLatch claimed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = workers.submit(() -> new TransactionTemplate(transactionManager).execute(transaction -> {
                var claim = traceabilityOutbox.claim(Duration.ofMinutes(1), 3).orElseThrow();
                claimed.countDown();
                try {
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                return claim;
            }));
            try {
                assertTrue(claimed.await(10, TimeUnit.SECONDS));
                var second = workers.submit(() -> traceabilityOutbox.claim(Duration.ofMinutes(1), 3));
                assertTrue(second.get(5, TimeUnit.SECONDS).isEmpty());
            } finally {
                release.countDown();
            }
            return first.get(5, TimeUnit.SECONDS);
        }
    }

    private long createOrder(long customer, long restaurant, long dish) {
        return orderService.createOrder(customer, restaurant, List.of(new OrderItem(dish, 2)));
    }

    private void assertInitialOrder(long orderId, long customer, long restaurant, List<OrderItem> expected) {
        StoredOrder order = jdbc.queryForObject("""
                SELECT customer_id, restaurant_id, employee_id, status, created_at FROM orders WHERE id = ?
                """, (rs, row) -> new StoredOrder(rs.getLong("customer_id"), rs.getLong("restaurant_id"),
                rs.getObject("employee_id", Long.class), rs.getString("status"),
                rs.getObject("created_at", LocalDateTime.class)), orderId);
        assertEquals(new StoredOrder(customer, restaurant, null, "PENDING", CREATED_AT_UTC), order);

        assertEquals(expected, jdbc.query("SELECT dish_id, quantity FROM order_items WHERE order_id = ? ORDER BY dish_id",
                (rs, row) -> new OrderItem(rs.getLong("dish_id"), rs.getInt("quantity")), orderId));
        List<StoredEvent> events = jdbc.query("""
                SELECT event_id, order_id, customer_id, restaurant_id, employee_id, previous_status,
                       new_status, occurred_at, published_at FROM order_outbox WHERE order_id = ?
                """, (rs, row) -> new StoredEvent(UUID.fromString(rs.getString("event_id")), rs.getLong("order_id"),
                rs.getLong("customer_id"), rs.getLong("restaurant_id"), rs.getObject("employee_id", Long.class),
                rs.getString("previous_status"), rs.getString("new_status"), rs.getObject("occurred_at", LocalDateTime.class),
                rs.getObject("published_at", LocalDateTime.class)), orderId);
        assertEquals(1, events.size());
        UUID eventId = events.getFirst().id();
        assertNotNull(eventId);
        assertEquals(new StoredEvent(eventId, orderId, customer, restaurant, null, null, "PENDING", CREATED_AT_UTC,
                null), events.getFirst());
    }

    private void assertNoOrderRows() {
        assertEquals(0L, count("SELECT COUNT(*) FROM order_outbox"));
        assertEquals(0L, count("SELECT COUNT(*) FROM order_items"));
        assertEquals(0L, count("SELECT COUNT(*) FROM orders"));
    }

    private static SQLException assertMysqlError(int expectedCode, Executable operation) {
        DataAccessException failure = assertThrows(DataAccessException.class, operation);
        SQLException cause = assertInstanceOf(SQLException.class, failure.getMostSpecificCause());
        assertEquals(expectedCode, cause.getErrorCode(), cause::getMessage);
        return cause;
    }

    private static void await(CountDownLatch latch) throws InterruptedException {
        assertTrue(latch.await(15, TimeUnit.SECONDS), "Concurrent operation did not reach its synchronization point");
    }

    private long insertRestaurant(String nit) {
        jdbc.update("""
                INSERT INTO restaurants (nit, owner_id, name, address, phone_number, logo_url)
                VALUES (?, ?, 'Restaurant', 'Address', '+573000000000', 'https://example.com/logo.png')
                """, nit, OWNER_ID);
        return jdbc.queryForObject("SELECT id FROM restaurants WHERE nit = ?", Long.class, nit);
    }

    private long insertDish(String name, long restaurant) {
        jdbc.update("""
                INSERT INTO dishes (name, price, description, image_url, restaurant_id, category_id, active)
                VALUES (?, 15000, 'Description', 'https://example.com/dish.png', ?,
                        (SELECT id FROM categories WHERE name = 'FAST_FOOD'), 1)
                """, name, restaurant);
        return jdbc.queryForObject("SELECT id FROM dishes WHERE name = ? AND restaurant_id = ?", Long.class, name, restaurant);
    }

    private void insertOrderHeader(long customer, long restaurant, String status) {
        jdbc.update("INSERT INTO orders (customer_id, restaurant_id, created_at, status) VALUES (?, ?, ?, ?)",
                customer, restaurant, CREATED_AT_UTC, status);
    }

    private long count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Long.class, arguments);
    }

    private record StoredOrder(long customerId, long restaurantId, Long employeeId, String status, LocalDateTime createdAt) {
    }

    private record StoredEvent(UUID id, long orderId, long customerId, long restaurantId, Long employeeId,
                               String previousStatus, String newStatus, LocalDateTime occurredAt, LocalDateTime publishedAt) {
    }
}
