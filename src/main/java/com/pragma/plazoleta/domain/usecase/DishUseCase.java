package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidDishPriceException;
import com.pragma.plazoleta.domain.exception.InvalidDishUpdateException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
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
    public void createDish(Dish dish) {
        if(!dish.validPrice()) throw new InvalidDishPriceException();
        if(!restaurantPersistencePort.existsById(dish.getRestaurantId())) throw new RestaurantNotFoundException();
        if(!categoryPersistencePort.existsById(dish.getCategoryId())) throw new CategoryNotFoundException();
        dish.setActive(true);
        dishPersistencePort.saveDish(dish);
    }

    @Override
    public void updateDish(Long dishId, Integer price, String description) {
        if (price == null && description == null) {
            throw new InvalidDishUpdateException("At least one of price or description is required");
        }
        if (price != null && price <= 0) {
            throw new InvalidDishPriceException();
        }
        if (description != null && (description.isBlank() || description.length() > 1000)) {
            throw new InvalidDishUpdateException("Description must be non-blank and at most 1000 characters");
        }

        Dish dish = dishPersistencePort.findById(dishId).orElseThrow(DishNotFoundException::new);
        if (price != null) {
            dish.setPrice(price);
        }
        if (description != null) {
            dish.setDescription(description);
        }
        dishPersistencePort.updateDish(dish);
    }
}
