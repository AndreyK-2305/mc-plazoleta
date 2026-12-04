package com.pragma.plazoleta.infrastructure.out.jpa.mapper;

import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.CategoryEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DishEntityMapperTest {

    private final IDishEntityMapper mapper = Mappers.getMapper(IDishEntityMapper.class);

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldMapDishToEntityAndLeaveRelationshipsForAdapter(boolean active) {
        Dish dish = Dish.builder()
                .name("Hamburger")
                .price(15000)
                .description("Classic hamburger")
                .imageUrl("https://example.com/hamburger.png")
                .restaurantId(31L)
                .categoryId(42L)
                .build();
        dish.setId(7L);
        dish.setActive(active);

        DishEntity entity = mapper.toEntity(dish);

        assertEquals(dish.getId(), entity.getId());
        assertEquals(dish.getName(), entity.getName());
        assertEquals(dish.getPrice(), entity.getPrice());
        assertEquals(dish.getDescription(), entity.getDescription());
        assertEquals(dish.getImageUrl(), entity.getImageUrl());
        assertEquals(active, entity.isActive());
        assertNull(entity.getRestaurant());
        assertNull(entity.getCategory());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldMapEntityToDishIncludingRelationshipIdsAndState(boolean active) {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setId(31L);
        CategoryEntity category = new CategoryEntity(42L, "FAST_FOOD", "Fast food dishes");
        DishEntity entity = new DishEntity(7L, "Hamburger", 15000, "Classic hamburger",
                "https://example.com/hamburger.png", restaurant, category, active);

        Dish dish = mapper.toDish(entity);

        assertEquals(entity.getId(), dish.getId());
        assertEquals(entity.getName(), dish.getName());
        assertEquals(entity.getPrice(), dish.getPrice());
        assertEquals(entity.getDescription(), dish.getDescription());
        assertEquals(entity.getImageUrl(), dish.getImageUrl());
        assertEquals(restaurant.getId(), dish.getRestaurantId());
        assertEquals(category.getId(), dish.getCategoryId());
        assertEquals(active, dish.isActive());
    }
}
