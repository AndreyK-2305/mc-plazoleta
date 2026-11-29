package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;

public interface IRestaurantServicePort {

    void createRestaurant(Restaurant restaurant);

    PaginatedResult<RestaurantSummary> listRestaurants(int page, int size);
}
