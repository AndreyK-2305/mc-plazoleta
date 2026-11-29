package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;

public interface IDishServicePort {

    void createDish(Dish dish, Long ownerId);

    PaginatedResult<DishSummary> listDishes(
            Long restaurantId,
            Long categoryId,
            int page,
            int size
    );

    void updateDishStatus(Long dishId, boolean active, Long ownerId);

    void updateDish(
            Long dishId,
            Integer price,
            String description,
            Long ownerId
    );
}