package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.exception.*;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.spi.ICategoryPersistencePort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

public class DishUseCase implements IDishServicePort {

    private final ICategoryPersistencePort  categoryPersistencePort;
    private final IDishPersistencePort dishPersistencePort;
    private final IRestaurantPersistencePort restaurantPersistencePort;

    public DishUseCase(ICategoryPersistencePort categoryPersistencePort, IDishPersistencePort dishPersistencePort, IRestaurantPersistencePort restaurantPersistencePort) {
        this.categoryPersistencePort = categoryPersistencePort;
        this.dishPersistencePort = dishPersistencePort;
        this.restaurantPersistencePort = restaurantPersistencePort;
    }

    @Override
    public void createDish(Dish dish, Long ownerId) {

        if (!dish.validPrice()) {
            throw new InvalidDishPriceException();
        }

        if (!restaurantPersistencePort.existsById(
                dish.getRestaurantId()
        )) {
            throw new RestaurantNotFoundException();
        }

        validateRestaurantOwnership(
                dish.getRestaurantId(), ownerId
        );

        if (!categoryPersistencePort.existsById(
                dish.getCategoryId()
        )) {
            throw new CategoryNotFoundException();
        }

        dish.setActive(true);
        dishPersistencePort.saveDish(dish);
    }

    @Override
    public void updateDish(
            Long dishId,
            Integer price,
            String description,
            Long ownerId
    ) {
        if (price == null && description == null) {
            throw new InvalidDishUpdateException(
                    DomainErrorMessages.AT_LEAST_ONE_OF_PRICE_OR_DESCRIPTION_IS
            );
        }

        if (price != null && price <= 0) {
            throw new InvalidDishPriceException();
        }

        if (description != null && (description.isBlank() || description.length() > 1000)) {
            throw new InvalidDishUpdateException(
                    DomainErrorMessages.DESCRIPTION_MUST_BE_NON_BLANK_AND_AT_MOST
            );
        }

        Dish dish = dishPersistencePort.findById(dishId)
                .orElseThrow(DishNotFoundException::new);

        validateRestaurantOwnership(
                dish.getRestaurantId(), ownerId
        );

        if (price != null) {
            dish.setPrice(price);
        }

        if (description != null) {
            dish.setDescription(description);
        }

        dishPersistencePort.updateDish(dish);
    }

    @Override
    public PaginatedResult<DishSummary> listDishes(
            Long restaurantId,
            Long categoryId,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new InvalidPaginationException(
                    DomainErrorMessages.PAGE_MUST_BE_GREATER_THAN_OR_EQUAL_TO
            );
        }

        if (size < 1 || size > 100) {
            throw new InvalidPaginationException(
                    DomainErrorMessages.SIZE_MUST_BE_BETWEEN_1_AND_100
            );
        }

        if (!restaurantPersistencePort.existsById(restaurantId)) {
            throw new RestaurantNotFoundException();
        }

        if (categoryId != null &&
                !categoryPersistencePort.existsById(categoryId)) {
            throw new CategoryNotFoundException();
        }

        return dishPersistencePort.listDishes(
                restaurantId,
                categoryId,
                page,
                size
        );
    }

    @Override
    public void updateDishStatus(Long dishId, boolean active, Long ownerId) {
        Dish dish = dishPersistencePort.findById(dishId).orElseThrow(DishNotFoundException::new);
        validateRestaurantOwnership(dish.getRestaurantId(), ownerId);
        dish.setActive(active);
        dishPersistencePort.updateDishStatus(dish);
    }

    private void validateRestaurantOwnership(
            Long restaurantId,
            Long ownerId
    ) {
        if (!restaurantPersistencePort.existsByIdAndOwnerId(
                restaurantId, ownerId
        )) {
            throw new RestaurantOwnershipException();
        }
    }
}
