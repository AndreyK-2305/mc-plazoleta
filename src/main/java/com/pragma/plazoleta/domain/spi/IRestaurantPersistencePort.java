package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.Restaurant;

public interface IRestaurantPersistencePort {

    boolean existsByNit(String nit);
    void saveRestaurant(Restaurant restaurant);
    boolean existsById(Long id);
    boolean existsByIdAndOwnerId(Long restaurantId, Long ownerId);

}
