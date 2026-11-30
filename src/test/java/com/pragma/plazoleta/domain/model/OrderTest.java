package com.pragma.plazoleta.domain.model;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.exception.OrderEmployeeMismatchException;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import org.junit.jupiter.params.provider.EnumSource;

import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderTest {

    private static final Instant CREATED_AT = Instant.parse("2026-11-29T15:30:00Z");
    private static final List<OrderItem> ITEMS = List.of(new OrderItem(7L, 2));

    @Test
    void shouldCreatePendingOrderWithoutAssigningIdOrEmployee() {
        Order order = Order.create(1L, 2L, CREATED_AT, ITEMS);

        assertNull(order.getId());
        assertNull(order.getEmployeeId());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(1L, order.getCustomerId());
        assertEquals(2L, order.getRestaurantId());
        assertEquals(CREATED_AT, order.getCreatedAt());
        assertEquals(ITEMS, order.getItems());
    }

    @Test
    void shouldKeepAnImmutableSnapshotOfTheItems() {
        List<OrderItem> input = new ArrayList<>(ITEMS);
        Order order = Order.create(1L, 2L, CREATED_AT, input);

        input.clear();
        List<OrderItem> orderItems = order.getItems();
        assertEquals(ITEMS, orderItems);
        assertThrows(UnsupportedOperationException.class, orderItems::clear);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldRejectNewOrdersWithoutItems(List<OrderItem> items) {
        assertThrows(InvalidOrderException.class, () -> Order.create(1L, 2L, CREATED_AT, items));
    }

    @Test
    void shouldRestorePersistedStateWithoutResettingIt() {
        Order order = Order.restore(10L, 1L, 2L, 3L, CREATED_AT, OrderStatus.READY, ITEMS);

        assertEquals(10L, order.getId());
        assertEquals(3L, order.getEmployeeId());
        assertEquals(OrderStatus.READY, order.getStatus());
        assertEquals(CREATED_AT, order.getCreatedAt());
        assertEquals(ITEMS, order.getItems());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectRestoringAnOrderWithAnInvalidId(Long id) {
        assertThrows(InvalidOrderException.class,
                () -> Order.restore(id, 1L, 2L, null, CREATED_AT, OrderStatus.PENDING, ITEMS));
    }

    @Test
    void shouldDeliverReadyOrder() {

        Order order = Order.restore(
                10L, 1L, 2L, 3L,
                CREATED_AT, OrderStatus.READY, ITEMS
        );

        Order delivered = order.markAsDelivered(3L);

        assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
        assertEquals(OrderStatus.READY, order.getStatus());
        assertEquals(order.getId(), delivered.getId());
        assertEquals(order.getEmployeeId(), delivered.getEmployeeId());
        assertEquals(order.getItems(), delivered.getItems());
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {"READY"},
            mode = EnumSource.Mode.EXCLUDE
    )
    void shouldRejectDeliveryFromInvalidState(OrderStatus status) {

        Order order = Order.restore(
                10L, 1L, 2L, 3L,
                CREATED_AT, status, ITEMS
        );

        assertThrows(
                InvalidOrderStateException.class,
                () -> order.markAsDelivered(3L)
        );
    }

    @Test
    void shouldRejectDeliveryByAnotherEmployee() {

        Order order = Order.restore(
                10L, 1L, 2L, 3L,
                CREATED_AT, OrderStatus.READY, ITEMS
        );

        assertThrows(
                OrderEmployeeMismatchException.class,
                () -> order.markAsDelivered(99L)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectDeliveryWithInvalidEmployeeId(Long employeeId) {

        Order order = Order.restore(
                10L, 1L, 2L, 3L,
                CREATED_AT, OrderStatus.READY, ITEMS
        );

        assertThrows(
                InvalidOrderException.class,
                () -> order.markAsDelivered(employeeId)
        );
    }

    @Test
    void shouldCancelPendingOrder() {

        Order order = Order.restore(
                10L, 1L, 2L, null,
                CREATED_AT, OrderStatus.PENDING, ITEMS
        );

        Order cancelled = order.cancel(1L);

        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(order.getId(), cancelled.getId());
        assertEquals(order.getCustomerId(), cancelled.getCustomerId());
        assertEquals(order.getItems(), cancelled.getItems());
        assertNull(cancelled.getEmployeeId());
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {"PENDING"},
            mode = EnumSource.Mode.EXCLUDE
    )
    void shouldRejectCancellationFromInvalidState(OrderStatus status) {

        Order order = Order.restore(
                10L, 1L, 2L, 3L,
                CREATED_AT, status, ITEMS
        );

        var exception = assertThrows(
                InvalidOrderStateException.class,
                () -> order.cancel(1L)
        );

        assertEquals(
                "Lo sentimos, tu pedido ya está en preparación y no puede cancelarse",
                exception.getMessage()
        );

        assertEquals(status, order.getStatus());
    }

    @Test
    void shouldRejectCancellationByAnotherCustomer() {

        Order order = Order.restore(
                10L, 1L, 2L, null,
                CREATED_AT, OrderStatus.PENDING, ITEMS
        );

        assertThrows(
                OrderNotFoundException.class,
                () -> order.cancel(99L)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectCancellationWithInvalidCustomerId(Long customerId) {

        Order order = Order.restore(
                10L, 1L, 2L, null,
                CREATED_AT, OrderStatus.PENDING, ITEMS
        );

        assertThrows(
                InvalidOrderException.class,
                () -> order.cancel(customerId)
        );
    }
}
