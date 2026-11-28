package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.CategoryEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DishJpaAdapterTest {

    private final Dish dish = new Dish("Hamburger", 15000, "Classic hamburger",
            "https://example.com/hamburger.png", 31L, 42L);
    private final DishEntity entity = new DishEntity();
    private final RestaurantEntity restaurant = new RestaurantEntity();
    private final CategoryEntity category = new CategoryEntity(42L, "FAST_FOOD", "Fast food dishes");

    @Mock
    private IDishRepository dishRepository;

    @Mock
    private IDishEntityMapper mapper;

    @Mock
    private IRestaurantRepository restaurantRepository;

    @Mock
    private ICategoryRepository categoryRepository;

    @InjectMocks
    private DishJpaAdapter adapter;

    @BeforeEach
    void setUp() {
        restaurant.setId(31L);
        when(mapper.toEntity(dish)).thenReturn(entity);
        when(restaurantRepository.getReferenceById(31L)).thenReturn(restaurant);
        when(categoryRepository.getReferenceById(42L)).thenReturn(category);
    }

    @Test
    void shouldAssignExistingReferencesAndSaveMappedEntity() {
        adapter.saveDish(dish);

        InOrder interactions = inOrder(mapper, restaurantRepository, categoryRepository, dishRepository);
        interactions.verify(mapper).toEntity(dish);
        interactions.verify(restaurantRepository).getReferenceById(31L);
        interactions.verify(categoryRepository).getReferenceById(42L);
        interactions.verify(dishRepository).save(entity);
        assertSame(restaurant, entity.getRestaurant());
        assertSame(category, entity.getCategory());
    }

    @Test
    void shouldPropagateUnexpectedPersistenceFailure() {
        DataIntegrityViolationException failure = new DataIntegrityViolationException("Database constraint failed");
        when(dishRepository.save(entity)).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> adapter.saveDish(dish)));

        verify(dishRepository).save(entity);
    }
}
