package com.pragma.plazoleta.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RestaurantTest {

    @ParameterizedTest
    @CsvSource({
            "Restaurante Central, false",
            "Restaurante 24, false",
            "123 Restaurante, false",
            "123456, true",
            "' 123456  ', true",
            "'123 456', false"
    })
    void shouldIdentifyNamesWithOnlyDigits(String name, boolean expected) {
        Restaurant restaurant = restaurantWithName(name);

        assertEquals(expected, restaurant.hasOnlyNumericName());
    }

    @Test
    void shouldReturnFalseForNullName() {
        Restaurant restaurant = restaurantWithName(null);

        assertFalse(restaurant.hasOnlyNumericName());
    }

    private Restaurant restaurantWithName(String name) {
        return new Restaurant(name, "001234567", "100 Main Street", "+573001234567",
                "https://example.com/logo.png", 1L);
    }
}
