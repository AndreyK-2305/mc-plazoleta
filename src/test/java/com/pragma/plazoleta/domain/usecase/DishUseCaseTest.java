package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidDishPriceException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.spi.ICategoryPersistencePort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DishUseCaseTest {

    @Mock
    private ICategoryPersistencePort categoryPersistencePort;

    @Mock
    private IDishPersistencePort dishPersistencePort;

    @Mock
    private IRestaurantPersistencePort restaurantPersistencePort;

    @InjectMocks
    private DishUseCase dishUseCase;

    private Dish dish;

    @BeforeEach
    void setUp() {
        dish = new Dish(
                "Hamburger",
                15000,
                "Classic hamburger",
                "https://example.com/hamburger.png",
                1L,
                2L
        );
    }

    @Test
    void shouldCreateDishWhenDataIsValid() {

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(categoryPersistencePort.existsById(2L))
                .thenReturn(true);

        dishUseCase.createDish(dish);

        assertTrue(dish.isActive());

        verify(restaurantPersistencePort).existsById(1L);
        verify(categoryPersistencePort).existsById(2L);
        verify(dishPersistencePort, times(1)).saveDish(dish);
    }

    @Test
    void shouldRejectDishWhenPriceIsZero() {

        dish.setPrice(0);

        assertThrows(
                InvalidDishPriceException.class,
                () -> dishUseCase.createDish(dish)
        );

        verifyNoInteractions(
                restaurantPersistencePort,
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectDishWhenPriceIsNegative() {

        dish.setPrice(-1000);

        assertThrows(
                InvalidDishPriceException.class,
                () -> dishUseCase.createDish(dish)
        );

        verifyNoInteractions(
                restaurantPersistencePort,
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectDishWhenPriceIsNull() {

        dish.setPrice(null);

        assertThrows(
                InvalidDishPriceException.class,
                () -> dishUseCase.createDish(dish)
        );

        verifyNoInteractions(
                restaurantPersistencePort,
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectDishWhenRestaurantDoesNotExist() {

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(false);

        assertThrows(
                RestaurantNotFoundException.class,
                () -> dishUseCase.createDish(dish)
        );

        verify(restaurantPersistencePort).existsById(1L);

        verifyNoInteractions(
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectDishWhenCategoryDoesNotExist() {

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(categoryPersistencePort.existsById(2L))
                .thenReturn(false);

        assertThrows(
                CategoryNotFoundException.class,
                () -> dishUseCase.createDish(dish)
        );

        verify(restaurantPersistencePort).existsById(1L);
        verify(categoryPersistencePort).existsById(2L);

        verifyNoInteractions(dishPersistencePort);
    }

    @Test
    void shouldCreateDishAsActive() {

        dish.setActive(false);

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(categoryPersistencePort.existsById(2L))
                .thenReturn(true);

        dishUseCase.createDish(dish);

        assertTrue(dish.isActive());

        verify(dishPersistencePort).saveDish(
                argThat(savedDish -> savedDish.isActive())
        );
    }
}