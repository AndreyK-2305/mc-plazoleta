package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IRestaurantServicePort;
import com.pragma.plazoleta.domain.exception.InvalidOwnerRoleException;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.domain.exception.InvalidRestaurantNameException;
import com.pragma.plazoleta.domain.exception.OwnerNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.IUserServiceClientPort;

public class RestaurantUseCase implements IRestaurantServicePort {

    private static final String OWNER_ROLE = "OWNER";

    private final IRestaurantPersistencePort restaurantPersistencePort;
    private final IUserServiceClientPort userServiceClientPort;

    public RestaurantUseCase(IRestaurantPersistencePort restaurantPersistencePort,
                             IUserServiceClientPort userServiceClientPort) {
        this.restaurantPersistencePort = restaurantPersistencePort;
        this.userServiceClientPort = userServiceClientPort;
    }

    @Override
    public PaginatedResult<RestaurantSummary> listRestaurants(int page, int size) {
        if (page < 0) {
            throw new InvalidPaginationException("Page must be greater than or equal to zero");
        }
        if (size < 1 || size > 100) {
            throw new InvalidPaginationException("Size must be between 1 and 100");
        }
        return restaurantPersistencePort.listRestaurants(page, size);
    }

    @Override
    public void createRestaurant(Restaurant restaurant) {
        if (restaurant.hasOnlyNumericName()) {
            throw new InvalidRestaurantNameException();
        }

        if (restaurantPersistencePort.existsByNit(restaurant.getNit())) {
            throw new RestaurantAlreadyExistsException();
        }

        String role = userServiceClientPort
                .findRoleByUserId(restaurant.getOwnerId())
                .orElseThrow(OwnerNotFoundException::new);

        if (!OWNER_ROLE.equals(role)) {
            throw new InvalidOwnerRoleException();
        }

        restaurantPersistencePort.saveRestaurant(restaurant);
    }
}
