package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.CategoryEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DishJpaAdapterTest {

    private final Dish dish = Dish.builder()
            .name("Hamburger")
            .price(15000)
            .description("Classic hamburger")
            .imageUrl("https://example.com/hamburger.png")
            .restaurantId(31L)
            .categoryId(42L)
            .build();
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

    @Test
    void shouldFindAndMapExistingDish() {
        when(dishRepository.findForUpdateById(7L)).thenReturn(Optional.of(entity));
        when(mapper.toDish(entity)).thenReturn(dish);

        assertSame(dish, adapter.findById(7L).orElseThrow());
        verify(dishRepository).findForUpdateById(7L);
        verify(mapper).toDish(entity);
    }

    @Test
    void shouldReturnEmptyWhenDishDoesNotExist() {
        when(dishRepository.findForUpdateById(7L)).thenReturn(Optional.empty());

        assertEquals(Optional.empty(), adapter.findById(7L));
        verifyNoInteractions(mapper);
    }

    @Test
    void shouldLoadDishesInOneBatchAndKeepInactiveResults() {
        List<Long> dishIds = List.of(7L, 8L, 99L);
        DishEntity inactiveEntity = new DishEntity(8L, "Inactive dish", 15000, "Description",
                "https://example.com/inactive.png", restaurant, category, false);
        Dish inactiveDish = Dish.builder()
                .name("Inactive dish")
                .price(15000)
                .description("Description")
                .imageUrl("https://example.com/inactive.png")
                .restaurantId(31L)
                .categoryId(42L)
                .build();
        inactiveDish.setId(8L);
        inactiveDish.setActive(false);
        when(dishRepository.findAllForUpdateByIdIn(dishIds)).thenReturn(List.of(entity, inactiveEntity));
        when(mapper.toDish(entity)).thenReturn(dish);
        when(mapper.toDish(inactiveEntity)).thenReturn(inactiveDish);

        assertEquals(List.of(dish, inactiveDish), adapter.findAllByIds(dishIds));

        verify(dishRepository).findAllForUpdateByIdIn(dishIds);
        verifyNoMoreInteractions(dishRepository);
    }

    @Test
    void shouldSetOnlyPriceAndDescriptionOnExistingEntity() {
        dish.setId(7L);
        dish.setPrice(20000);
        dish.setDescription("New description");
        RestaurantEntity storedRestaurant = new RestaurantEntity();
        storedRestaurant.setId(15L);
        CategoryEntity storedCategory = new CategoryEntity(16L, "STARTERS", "Appetizers");
        DishEntity stored = new DishEntity(7L, "Stored name", 15000, "Old description",
                "https://example.com/stored.png", storedRestaurant, storedCategory, false);
        when(dishRepository.findById(7L)).thenReturn(Optional.of(stored));

        adapter.updateDish(dish);

        assertEquals(20000, stored.getPrice());
        assertEquals("New description", stored.getDescription());
        assertEquals(7L, stored.getId());
        assertEquals("Stored name", stored.getName());
        assertEquals("https://example.com/stored.png", stored.getImageUrl());
        assertSame(storedRestaurant, stored.getRestaurant());
        assertSame(storedCategory, stored.getCategory());
        assertFalse(stored.isActive());
        verify(dishRepository).findById(7L);
        verifyNoMoreInteractions(dishRepository);
        verifyNoInteractions(mapper, restaurantRepository, categoryRepository);
    }

    @Test
    void shouldRejectUpdateIfEntityNoLongerExists() {
        dish.setId(7L);
        when(dishRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(DishNotFoundException.class, () -> adapter.updateDish(dish));

        verify(dishRepository).findById(7L);
        verifyNoMoreInteractions(dishRepository);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldChangeOnlyActiveOnExistingEntity(boolean active) {
        dish.setId(7L);
        dish.setActive(active);
        DishEntity stored = new DishEntity(7L, "Stored name", 21000, "Stored description",
                "https://example.com/stored.png", restaurant, category, !active);
        when(dishRepository.findById(7L)).thenReturn(Optional.of(stored));

        adapter.updateDishStatus(dish);

        assertEquals(active, stored.isActive());
        assertEquals(7L, stored.getId());
        assertEquals("Stored name", stored.getName());
        assertEquals(21000, stored.getPrice());
        assertEquals("Stored description", stored.getDescription());
        assertEquals("https://example.com/stored.png", stored.getImageUrl());
        assertSame(restaurant, stored.getRestaurant());
        assertSame(category, stored.getCategory());
        verify(dishRepository).findById(7L);
        verifyNoMoreInteractions(dishRepository);
        verifyNoInteractions(mapper, restaurantRepository, categoryRepository);
    }

    @Test
    void shouldRejectStatusChangeIfEntityDoesNotExist() {
        dish.setId(7L);
        when(dishRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(DishNotFoundException.class, () -> adapter.updateDishStatus(dish));

        verify(dishRepository).findById(7L);
        verifyNoMoreInteractions(dishRepository);
    }

    private void stubCreation() {
        restaurant.setId(31L);
        when(mapper.toEntity(dish)).thenReturn(entity);
        when(restaurantRepository.getReferenceById(31L)).thenReturn(restaurant);
        when(categoryRepository.getReferenceById(42L)).thenReturn(category);
    }

    @Test
    void shouldAssignExistingReferencesAndSaveMappedEntity() {
        stubCreation();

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
        stubCreation();
        DataIntegrityViolationException failure = new DataIntegrityViolationException("Database constraint failed");
        when(dishRepository.save(entity)).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> adapter.saveDish(dish)));

        verify(dishRepository).save(entity);
    }
}
