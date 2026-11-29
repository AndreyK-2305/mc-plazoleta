package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.Dish;

public interface IDishServicePort {

    void createDish(Dish dish, Long ownerId);

    void updateDish(
            Long dishId,
            Integer price,
            String description,
            Long ownerId
    );
}