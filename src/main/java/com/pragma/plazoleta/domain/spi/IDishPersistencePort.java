package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface IDishPersistencePort {
    void saveDish(Dish dish);

    Optional<Dish> findById(Long id);

    /** Finds the requested dishes in a batch, including inactive dishes. Missing IDs are omitted. */
    List<Dish> findAllByIds(Collection<Long> dishIds);

    void updateDish(Dish dish);

    void updateDishStatus(Dish dish);

    PaginatedResult<DishSummary> listDishes(
            Long restaurantId,
            Long categoryId,
            int page,
            int size);
}
