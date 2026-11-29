package com.pragma.plazoleta.domain.model;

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
}
