package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.domain.model.Restaurant;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RestaurantRequestMapperTest {

    private final IRestaurantRequestMapper restaurantRequestMapper =
            Mappers.getMapper(IRestaurantRequestMapper.class);

    @Test
    void shouldMapAllBusinessFieldsAndLeaveIdUnset() {
        RestaurantRequestDto request = new RestaurantRequestDto(
                "Central 24", "001234567", "100 Main Street", "+573001234567",
                "https://example.com/logo.png", 42L);

        Restaurant restaurant = restaurantRequestMapper.toRestaurant(request);

        assertEquals(request.getName(), restaurant.getName());
        assertEquals(request.getNit(), restaurant.getNit());
        assertEquals(request.getAddress(), restaurant.getAddress());
        assertEquals(request.getPhoneNumber(), restaurant.getPhoneNumber());
        assertEquals(request.getLogoUrl(), restaurant.getLogoUrl());
        assertEquals(request.getOwnerId(), restaurant.getOwnerId());
        assertNull(restaurant.getId());
    }
}
