package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderItemTest {

    @Test
    void shouldPreserveValidDishAndQuantity() {
        OrderItem item = new OrderItem(7L, 3);

        assertEquals(7L, item.dishId());
        assertEquals(3, item.quantity());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidDishIds(Long dishId) {
        assertThrows(InvalidOrderException.class, () -> new OrderItem(dishId, 1));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1})
    void shouldRejectInvalidQuantities(Integer quantity) {
        assertThrows(InvalidOrderException.class, () -> new OrderItem(7L, quantity));
    }
}
