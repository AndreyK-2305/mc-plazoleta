package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
import com.pragma.plazoleta.domain.constants.RoleConstants;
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
            throw new InvalidPaginationException(DomainErrorMessages.PAGE_MUST_BE_GREATER_THAN_OR_EQUAL_TO);
        }
        if (size < 1 || size > 100) {
            throw new InvalidPaginationException(DomainErrorMessages.SIZE_MUST_BE_BETWEEN_1_AND_100);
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

        if (!RoleConstants.OWNER_ROLE.equals(role)) {
            throw new InvalidOwnerRoleException();
        }

        restaurantPersistencePort.saveRestaurant(restaurant);
    }
}
