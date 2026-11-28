package com.pragma.plazoleta.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DishTest {

    private final Dish dish = new Dish("Hamburger", 15000, "Classic hamburger",
            "https://example.com/hamburger.png", 1L, 2L);

    @Test
    void shouldStartActive() {
        assertTrue(dish.isActive());
    }

    @Test
    void shouldAcceptPositivePrice() {
        assertTrue(dish.validPrice());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1})
    void shouldRejectInvalidPrice(Integer price) {
        dish.setPrice(price);

        assertFalse(dish.validPrice());
    }

    @Test
    void shouldAllowChangingActiveState() {
        dish.setActive(false);
        assertFalse(dish.isActive());

        dish.setActive(true);
        assertTrue(dish.isActive());
    }
}
