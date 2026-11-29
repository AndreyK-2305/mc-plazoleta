package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.spi.ICategoryPersistencePort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DishListingUseCaseTest {

    @Mock
    private ICategoryPersistencePort categoryPersistencePort;

    @Mock
    private IDishPersistencePort dishPersistencePort;

    @Mock
    private IRestaurantPersistencePort restaurantPersistencePort;

    @InjectMocks
    private DishUseCase dishUseCase;

    private final DishSummary dish = new DishSummary(
            7L,
            "Hamburger",
            15000,
            "Classic hamburger",
            "https://example.com/hamburger.png",
            2L
    );

    @Test
    void shouldListDishesWithoutCategoryFilter() {

        PaginatedResult<DishSummary> expected =
                new PaginatedResult<>(List.of(dish), 0, 10, 1, 1);

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(dishPersistencePort.listDishes(1L, null, 0, 10))
                .thenReturn(expected);

        PaginatedResult<DishSummary> result =
                dishUseCase.listDishes(1L, null, 0, 10);

        assertSame(expected, result);

        verify(restaurantPersistencePort).existsById(1L);
        verify(dishPersistencePort).listDishes(1L, null, 0, 10);
        verifyNoInteractions(categoryPersistencePort);
    }

    @Test
    void shouldListDishesWithCategoryFilter() {

        PaginatedResult<DishSummary> expected =
                new PaginatedResult<>(List.of(dish), 0, 10, 1, 1);

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(categoryPersistencePort.existsById(2L))
                .thenReturn(true);

        when(dishPersistencePort.listDishes(1L, 2L, 0, 10))
                .thenReturn(expected);

        PaginatedResult<DishSummary> result =
                dishUseCase.listDishes(1L, 2L, 0, 10);

        assertSame(expected, result);

        verify(restaurantPersistencePort).existsById(1L);
        verify(categoryPersistencePort).existsById(2L);
        verify(dishPersistencePort).listDishes(1L, 2L, 0, 10);
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 10",
            "0, 0",
            "0, -1",
            "0, 101"
    })
    void shouldRejectInvalidPagination(int page, int size) {

        assertThrows(
                InvalidPaginationException.class,
                () -> dishUseCase.listDishes(1L, null, page, size)
        );

        verifyNoInteractions(
                restaurantPersistencePort,
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectNonexistentRestaurant() {

        when(restaurantPersistencePort.existsById(99L))
                .thenReturn(false);

        assertThrows(
                RestaurantNotFoundException.class,
                () -> dishUseCase.listDishes(99L, 2L, 0, 10)
        );

        verify(restaurantPersistencePort).existsById(99L);

        verifyNoInteractions(
                categoryPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectNonexistentCategory() {

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(categoryPersistencePort.existsById(99L))
                .thenReturn(false);

        assertThrows(
                CategoryNotFoundException.class,
                () -> dishUseCase.listDishes(1L, 99L, 0, 10)
        );

        verify(categoryPersistencePort).existsById(99L);
        verifyNoInteractions(dishPersistencePort);
    }

    @Test
    void shouldReturnEmptyPageWhenNoDishesExist() {

        PaginatedResult<DishSummary> empty =
                new PaginatedResult<>(List.of(), 0, 10, 0, 0);

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(dishPersistencePort.listDishes(1L, null, 0, 10))
                .thenReturn(empty);

        PaginatedResult<DishSummary> result =
                dishUseCase.listDishes(1L, null, 0, 10);

        assertTrue(result.content().isEmpty());
        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
    }
}