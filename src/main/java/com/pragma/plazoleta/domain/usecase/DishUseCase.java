package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidDishPriceException;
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
}
