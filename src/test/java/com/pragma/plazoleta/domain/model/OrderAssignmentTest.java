package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrderAssignmentTest {
    private static final Instant TIME = Instant.parse("2026-01-01T00:00:00Z");
    private final List<OrderItem> items = List.of(new OrderItem(5L, 2));

    @Test
    void shouldAssignWithoutChangingOriginal() {
        Order original = Order.restore(1L, 2L, 3L, null, TIME, OrderStatus.PENDING, items);
        Order assigned = original.assignTo(7L);
        assertEquals(1L, assigned.getId());
        assertEquals(2L, assigned.getCustomerId());
        assertEquals(3L, assigned.getRestaurantId());
        assertEquals(TIME, assigned.getCreatedAt());
        assertEquals(items, assigned.getItems());
        assertEquals(7L, assigned.getEmployeeId());
        assertEquals(OrderStatus.IN_PREPARATION, assigned.getStatus());
        assertNull(original.getEmployeeId());
        assertEquals(OrderStatus.PENDING, original.getStatus());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidEmployee(Long employeeId) {
        Order order = Order.restore(1L, 2L, 3L, null, TIME, OrderStatus.PENDING, items);
        assertThrows(InvalidOrderException.class, () -> order.assignTo(employeeId));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectNonPendingOrders(OrderStatus status) {
        Order order = Order.restore(1L, 2L, 3L, null, TIME, status, items);
        assertThrows(InvalidOrderStateException.class, () -> order.assignTo(7L));
    }

    @Test
    void shouldRejectAlreadyAssignedPendingOrder() {
        Order order = Order.restore(1L, 2L, 3L, 8L, TIME, OrderStatus.PENDING, items);
        assertThrows(InvalidOrderStateException.class, () -> order.assignTo(7L));
    }
}
