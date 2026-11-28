package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IRestaurantServicePort;
import com.pragma.plazoleta.domain.exception.InvalidOwnerRoleException;
import com.pragma.plazoleta.domain.exception.InvalidRestaurantNameException;
import com.pragma.plazoleta.domain.exception.OwnerNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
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
