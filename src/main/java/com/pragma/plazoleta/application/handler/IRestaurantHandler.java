package com.pragma.plazoleta.application.handler;

import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantSummaryResponseDto;

public interface IRestaurantHandler {

    void createRestaurant(RestaurantRequestDto restaurantRequestDto);

    PaginatedResponseDto<RestaurantSummaryResponseDto> listRestaurants(int page, int size);
}
