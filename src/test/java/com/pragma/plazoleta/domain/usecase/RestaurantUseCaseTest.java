package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.InvalidOwnerRoleException;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.domain.exception.InvalidRestaurantNameException;
import com.pragma.plazoleta.domain.exception.OwnerNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.IUserServiceClientPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestaurantUseCaseTest {

    private static final String NIT = "001234567";
    private static final Long OWNER_ID = 1L;

    @Mock
    private IRestaurantPersistencePort restaurantPersistencePort;

    @Mock
    private IUserServiceClientPort userServiceClientPort;

    @InjectMocks
    private RestaurantUseCase restaurantUseCase;

    @ParameterizedTest
    @CsvSource({"0, 1", "2, 100"})
    void shouldDelegateValidPaginationAndAvoidCallingUsers(int page, int size) {
        PaginatedResult<RestaurantSummary> expected = new PaginatedResult<>(List.of(), page, size, 0, 0);
        when(restaurantPersistencePort.listRestaurants(page, size)).thenReturn(expected);

        assertEquals(expected, restaurantUseCase.listRestaurants(page, size));
        verify(restaurantPersistencePort).listRestaurants(page, size);
        verifyNoInteractions(userServiceClientPort);
    }

    @ParameterizedTest
    @CsvSource({"-1, 10", "0, 0", "0, -1", "0, 101"})
    void shouldRejectInvalidPaginationBeforeCallingEitherPort(int page, int size) {
        assertThrows(InvalidPaginationException.class, () -> restaurantUseCase.listRestaurants(page, size));

        verifyNoInteractions(restaurantPersistencePort, userServiceClientPort);
    }

    @Test
    void shouldSaveRestaurantWhenUserIsAnOwner() {
        // Arrange
        Restaurant restaurant = restaurantWithName("Central 24");
        when(restaurantPersistencePort.existsByNit(NIT)).thenReturn(false);
        when(userServiceClientPort.findRoleByUserId(OWNER_ID)).thenReturn(Optional.of("OWNER"));

        // Act
        restaurantUseCase.createRestaurant(restaurant);

        // Assert
        InOrder calls = inOrder(restaurantPersistencePort, userServiceClientPort);
        calls.verify(restaurantPersistencePort).existsByNit(NIT);
        calls.verify(userServiceClientPort).findRoleByUserId(OWNER_ID);
        calls.verify(restaurantPersistencePort).saveRestaurant(restaurant);
    }

    @Test
    void shouldRejectNumericNameBeforeConsultingEitherPort() {
        // Arrange
        Restaurant restaurant = restaurantWithName(" 123456 ");

        // Act
        assertThrows(InvalidRestaurantNameException.class, () -> restaurantUseCase.createRestaurant(restaurant));

        // Assert
        verifyNoInteractions(restaurantPersistencePort, userServiceClientPort);
    }

    @Test
    void shouldRejectDuplicateNitBeforeLookingUpOwner() {
        // Arrange
        Restaurant restaurant = restaurantWithName("Central 24");
        when(restaurantPersistencePort.existsByNit(NIT)).thenReturn(true);

        // Act
        assertThrows(RestaurantAlreadyExistsException.class, () -> restaurantUseCase.createRestaurant(restaurant));

        // Assert
        verify(restaurantPersistencePort).existsByNit(NIT);
        verifyNoInteractions(userServiceClientPort);
        verify(restaurantPersistencePort, never()).saveRestaurant(any());
    }

    @Test
    void shouldRejectMissingOwner() {
        // Arrange
        Restaurant restaurant = restaurantWithName("Central 24");
        when(restaurantPersistencePort.existsByNit(NIT)).thenReturn(false);
        when(userServiceClientPort.findRoleByUserId(OWNER_ID)).thenReturn(Optional.empty());

        // Act
        assertThrows(OwnerNotFoundException.class, () -> restaurantUseCase.createRestaurant(restaurant));

        // Assert
        verify(restaurantPersistencePort, never()).saveRestaurant(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "CUSTOMER", "EMPLOYEE"})
    void shouldRejectUserWithoutOwnerRole(String role) {
        // Arrange
        Restaurant restaurant = restaurantWithName("Central 24");
        when(restaurantPersistencePort.existsByNit(NIT)).thenReturn(false);
        when(userServiceClientPort.findRoleByUserId(OWNER_ID)).thenReturn(Optional.of(role));

        // Act
        assertThrows(InvalidOwnerRoleException.class, () -> restaurantUseCase.createRestaurant(restaurant));

        // Assert
        verify(restaurantPersistencePort, never()).saveRestaurant(any());
    }

    @Test
    void shouldPropagateUnexpectedOwnerLookupFailure() {
        // Arrange
        Restaurant restaurant = restaurantWithName("Central 24");
        IllegalStateException lookupFailure = new IllegalStateException("Users service unavailable");
        when(restaurantPersistencePort.existsByNit(NIT)).thenReturn(false);
        when(userServiceClientPort.findRoleByUserId(OWNER_ID)).thenThrow(lookupFailure);

        // Act
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> restaurantUseCase.createRestaurant(restaurant));

        // Assert
        assertSame(lookupFailure, thrown);
        verify(restaurantPersistencePort, never()).saveRestaurant(any());
    }

    private Restaurant restaurantWithName(String name) {
        return Restaurant.builder()
                .name(name)
                .nit(NIT)
                .address("100 Main Street")
                .phoneNumber("+573001234567")
                .logoUrl("https://example.com/logo.png")
                .ownerId(OWNER_ID)
                .build();
    }
}
