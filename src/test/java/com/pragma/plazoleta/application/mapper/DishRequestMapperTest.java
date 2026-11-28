package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.domain.model.Dish;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DishRequestMapperTest {

    private final IDishRequestMapper mapper = Mappers.getMapper(IDishRequestMapper.class);

    @Test
    void shouldMapBusinessFieldsAndInitializeNewDish() {
        DishRequestDto request = new DishRequestDto("Hamburger", 15000, "Classic hamburger",
                "https://example.com/hamburger.png", 31L, 42L);

        Dish dish = mapper.toDish(request);

        assertEquals(request.getName(), dish.getName());
        assertEquals(request.getPrice(), dish.getPrice());
        assertEquals(request.getDescription(), dish.getDescription());
        assertEquals(request.getImageUrl(), dish.getImageUrl());
        assertEquals(request.getRestaurantId(), dish.getRestaurantId());
        assertEquals(request.getCategoryId(), dish.getCategoryId());
        assertNull(dish.getId());
        assertTrue(dish.isActive());
    }
}
