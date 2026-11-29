package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;

public interface IRestaurantPersistencePort {

    PaginatedResult<RestaurantSummary> listRestaurants(int page, int size);

    boolean existsByNit(String nit);
    void saveRestaurant(Restaurant restaurant);
    boolean existsById(Long id);
    boolean existsByIdAndOwnerId(Long restaurantId, Long ownerId);

}
