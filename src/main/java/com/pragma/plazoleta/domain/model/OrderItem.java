package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.exception.InvalidOrderException;

public record OrderItem(Long dishId, Integer quantity) {

    public OrderItem {
        if (dishId == null || dishId <= 0) {
            throw new InvalidOrderException("Dish ID must be positive");
        }
        if (quantity == null || quantity <= 0) {
            throw new InvalidOrderException("Dish quantity must be positive");
        }
    }
}
