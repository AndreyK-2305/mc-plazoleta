package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.exception.OrderEmployeeMismatchException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrderReadyTest {

    private static final Long ORDER_ID = 1L;
    private static final Long CUSTOMER_ID = 2L;
    private static final Long RESTAURANT_ID = 3L;
    private static final Long EMPLOYEE_ID = 4L;

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-29T15:00:00Z");

    private static final List<OrderItem> ITEMS =
            List.of(new OrderItem(5L, 2));

    @Test
    void shouldMarkOrderAsReadyAndPreserveAggregate() {

        Order original = order(OrderStatus.IN_PREPARATION);

        Order ready = original.markAsReady(EMPLOYEE_ID);

        assertEquals(OrderStatus.READY, ready.getStatus());

        assertEquals(ORDER_ID, ready.getId());
        assertEquals(CUSTOMER_ID, ready.getCustomerId());
        assertEquals(RESTAURANT_ID, ready.getRestaurantId());
        assertEquals(EMPLOYEE_ID, ready.getEmployeeId());
        assertEquals(CREATED_AT, ready.getCreatedAt());
        assertEquals(ITEMS, ready.getItems());
    }

    @Test
    void shouldPreserveOriginalOrderAfterTransition() {

        Order original = order(OrderStatus.IN_PREPARATION);

        Order ready = original.markAsReady(EMPLOYEE_ID);

        assertNotSame(original, ready);

        assertEquals(
                OrderStatus.IN_PREPARATION,
                original.getStatus()
        );

        assertEquals(
                OrderStatus.READY,
                ready.getStatus()
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {
                    "PENDING",
                    "CANCELLED",
                    "READY",
                    "DELIVERED"
            }
    )
    void shouldRejectInvalidOrderStates(OrderStatus status) {

        Order original = order(status);

        assertThrows(
                InvalidOrderStateException.class,
                () -> original.markAsReady(EMPLOYEE_ID)
        );

        assertEquals(status, original.getStatus());
    }

    @Test
    void shouldRejectEmployeeNotAssignedToOrder() {

        Order original = order(OrderStatus.IN_PREPARATION);

        assertThrows(
                OrderEmployeeMismatchException.class,
                () -> original.markAsReady(99L)
        );

        assertEquals(
                OrderStatus.IN_PREPARATION,
                original.getStatus()
        );
    }

    private Order order(OrderStatus status) {

        Long assignedEmployee =
                status == OrderStatus.PENDING
                        ? null
                        : EMPLOYEE_ID;

        return Order.restore(
                ORDER_ID,
                CUSTOMER_ID,
                RESTAURANT_ID,
                assignedEmployee,
                CREATED_AT,
                status,
                ITEMS
        );
    }
}