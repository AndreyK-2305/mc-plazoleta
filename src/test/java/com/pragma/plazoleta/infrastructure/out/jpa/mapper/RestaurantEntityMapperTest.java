package com.pragma.plazoleta.infrastructure.out.jpa.mapper;

import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RestaurantEntityMapperTest {

    private final IRestaurantEntityMapper mapper = Mappers.getMapper(IRestaurantEntityMapper.class);

    @Test
    void shouldMapRestaurantToEntityWithAllFields() {
        Restaurant restaurant = Restaurant.builder()
                .name("Restaurant 24")
                .nit("001234567")
                .address("Main Street")
                .phoneNumber("+573000000000")
                .logoUrl("https://example.com/logo.png")
                .ownerId(42L)
                .build();
        restaurant.setId(7L);

        RestaurantEntity entity = mapper.toEntity(restaurant);

        assertEquals(restaurant.getId(), entity.getId());
        assertEquals(restaurant.getName(), entity.getName());
        assertEquals(restaurant.getNit(), entity.getNit());
        assertEquals(restaurant.getAddress(), entity.getAddress());
        assertEquals(restaurant.getPhoneNumber(), entity.getPhoneNumber());
        assertEquals(restaurant.getLogoUrl(), entity.getLogoUrl());
        assertEquals(restaurant.getOwnerId(), entity.getOwnerId());
    }

    @Test
    void shouldMapEntityToRestaurantWithAllFields() {
        RestaurantEntity entity = new RestaurantEntity(7L, "Restaurant 24", "001234567", "Main Street",
                "+573000000000", "https://example.com/logo.png", 42L);

        Restaurant restaurant = mapper.toRestaurant(entity);

        assertEquals(entity.getId(), restaurant.getId());
        assertEquals(entity.getName(), restaurant.getName());
        assertEquals(entity.getNit(), restaurant.getNit());
        assertEquals(entity.getAddress(), restaurant.getAddress());
        assertEquals(entity.getPhoneNumber(), restaurant.getPhoneNumber());
        assertEquals(entity.getLogoUrl(), restaurant.getLogoUrl());
        assertEquals(entity.getOwnerId(), restaurant.getOwnerId());
    }
}
