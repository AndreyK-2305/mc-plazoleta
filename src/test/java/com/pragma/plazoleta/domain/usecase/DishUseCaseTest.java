package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidDishPriceException;
import com.pragma.plazoleta.domain.exception.InvalidDishUpdateException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantOwnershipException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.spi.ICategoryPersistencePort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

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

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "false, false", "true, true"})
    void shouldSetTheRequestedStatusAfterCheckingOwnership(boolean initial, boolean requested) {
        dish.setActive(initial);
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.of(dish));
        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(true);

        dishUseCase.updateDishStatus(7L, requested, 11L);

        assertEquals(requested, dish.isActive());
        InOrder operations = inOrder(dishPersistencePort, restaurantPersistencePort);
        operations.verify(dishPersistencePort).findById(7L);
        operations.verify(restaurantPersistencePort).existsByIdAndOwnerId(1L, 11L);
        operations.verify(dishPersistencePort).updateDishStatus(dish);
        operations.verifyNoMoreInteractions();
        verifyNoMoreInteractions(dishPersistencePort, restaurantPersistencePort);
        verifyNoInteractions(categoryPersistencePort);
    }

    @Test
    void shouldRejectStatusChangeForMissingDish() {
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.empty());

        assertThrows(DishNotFoundException.class, () -> dishUseCase.updateDishStatus(7L, false, 11L));

        verify(dishPersistencePort).findById(7L);
        verifyNoMoreInteractions(dishPersistencePort);
        verifyNoInteractions(restaurantPersistencePort, categoryPersistencePort);
    }

    @Test
    void shouldRejectForeignOwnerBeforeChangingStatusOrPersisting() {
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.of(dish));
        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(false);

        assertThrows(RestaurantOwnershipException.class, () -> dishUseCase.updateDishStatus(7L, false, 11L));

        assertTrue(dish.isActive());
        verify(dishPersistencePort).findById(7L);
        verifyNoMoreInteractions(dishPersistencePort);
        verifyNoInteractions(categoryPersistencePort);
    }

    @BeforeEach
    void setUp() {
        dish = Dish.builder()
                .name("Hamburger")
                .price(15000)
                .description("Classic hamburger")
                .imageUrl("https://example.com/hamburger.png")
                .restaurantId(1L)
                .categoryId(2L)
                .build();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "20000, New description, 20000, New description",
            "20000, NULL, 20000, Classic hamburger",
            "NULL, New description, 15000, New description"
    })
    void shouldUpdateOnlySuppliedFields(Integer price, String description, int expectedPrice, String expectedDescription) {
        dish.setId(7L);
        dish.setActive(false);
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.of(dish));
        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(true);

        dishUseCase.updateDish(7L, price, description, 11L);

        assertEquals(expectedPrice, dish.getPrice());
        assertEquals(expectedDescription, dish.getDescription());
        assertEquals(7L, dish.getId());
        assertEquals("Hamburger", dish.getName());
        assertEquals("https://example.com/hamburger.png", dish.getImageUrl());
        assertEquals(1L, dish.getRestaurantId());
        assertEquals(2L, dish.getCategoryId());
        assertFalse(dish.isActive());
        InOrder operations = inOrder(dishPersistencePort, restaurantPersistencePort);
        operations.verify(dishPersistencePort).findById(7L);
        operations.verify(restaurantPersistencePort).existsByIdAndOwnerId(1L, 11L);
        operations.verify(dishPersistencePort).updateDish(dish);
        verifyNoMoreInteractions(dishPersistencePort, restaurantPersistencePort);
        verifyNoInteractions(categoryPersistencePort);
    }

    @Test
    void shouldRejectUpdateOfMissingDish() {
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.empty());

        assertThrows(DishNotFoundException.class, () -> dishUseCase.updateDish(7L, 20000, null, 11L));

        verify(dishPersistencePort).findById(7L);
        verifyNoMoreInteractions(dishPersistencePort);
        verifyNoInteractions(restaurantPersistencePort, categoryPersistencePort);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void shouldRejectNonPositivePriceBeforeLookingUpDish(int price) {
        assertThrows(InvalidDishPriceException.class, () -> dishUseCase.updateDish(7L, price, "New description", 11L));

        verifyNoInteractions(dishPersistencePort, restaurantPersistencePort, categoryPersistencePort);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t\n", "\u2003"})
    void shouldRejectBlankDescriptionBeforeLookingUpDish(String description) {
        assertThrows(InvalidDishUpdateException.class, () -> dishUseCase.updateDish(7L, 20000, description, 11L));

        verifyNoInteractions(dishPersistencePort, restaurantPersistencePort, categoryPersistencePort);
    }

    @Test
    void shouldRejectLongDescriptionBeforeLookingUpDish() {
        String description = "a".repeat(1001);

        assertThrows(InvalidDishUpdateException.class, () -> dishUseCase.updateDish(7L, null, description, 11L));

        verifyNoInteractions(dishPersistencePort, restaurantPersistencePort, categoryPersistencePort);
    }

    @Test
    void shouldRejectUpdateWithoutFieldsBeforeLookingUpDish() {
        assertThrows(InvalidDishUpdateException.class, () -> dishUseCase.updateDish(7L, null, null, 11L));

        verifyNoInteractions(dishPersistencePort, restaurantPersistencePort, categoryPersistencePort);
    }

    @Test
    void shouldRejectCreationForAnotherOwnerBeforeCheckingCategory() {
        when(restaurantPersistencePort.existsById(1L)).thenReturn(true);
        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(false);

        assertThrows(RestaurantOwnershipException.class, () -> dishUseCase.createDish(dish, 11L));
        verifyNoInteractions(categoryPersistencePort, dishPersistencePort);
    }

    @Test
    void shouldRejectUpdateForAnotherOwnerBeforeMutatingDish() {
        when(dishPersistencePort.findById(7L)).thenReturn(Optional.of(dish));
        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(false);

        assertThrows(RestaurantOwnershipException.class, () -> dishUseCase.updateDish(7L, 20000, "New", 11L));
        assertEquals(15000, dish.getPrice());
        assertEquals("Classic hamburger", dish.getDescription());
        verify(dishPersistencePort).findById(7L);
        verifyNoMoreInteractions(dishPersistencePort);
        verifyNoInteractions(categoryPersistencePort);
    }

    @Test
    void shouldCreateDishWhenDataIsValid() {

        when(restaurantPersistencePort.existsById(1L))
                .thenReturn(true);

        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(true);
        when(categoryPersistencePort.existsById(2L))
                .thenReturn(true);

        dishUseCase.createDish(dish, 11L);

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
                () -> dishUseCase.createDish(dish, 11L)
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
                () -> dishUseCase.createDish(dish, 11L)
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
                () -> dishUseCase.createDish(dish, 11L)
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
                () -> dishUseCase.createDish(dish, 11L)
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

        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(true);
        when(categoryPersistencePort.existsById(2L))
                .thenReturn(false);

        assertThrows(
                CategoryNotFoundException.class,
                () -> dishUseCase.createDish(dish, 11L)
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

        when(restaurantPersistencePort.existsByIdAndOwnerId(1L, 11L)).thenReturn(true);
        when(categoryPersistencePort.existsById(2L))
                .thenReturn(true);

        dishUseCase.createDish(dish, 11L);

        assertTrue(dish.isActive());

        verify(dishPersistencePort).saveDish(argThat(Dish::isActive));
    }
}
