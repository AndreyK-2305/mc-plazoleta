package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantSummaryResponseDto;
import com.pragma.plazoleta.application.mapper.IRestaurantSummaryResponseMapper;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.application.mapper.IRestaurantRequestMapper;
import com.pragma.plazoleta.domain.api.IRestaurantServicePort;
import com.pragma.plazoleta.domain.exception.DomainException;
import com.pragma.plazoleta.domain.exception.InvalidOwnerRoleException;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestaurantHandlerTest {

    @Mock
    private IRestaurantServicePort restaurantServicePort;

    @Mock
    private IRestaurantRequestMapper restaurantRequestMapper;

    @Mock
    private IRestaurantSummaryResponseMapper summaryMapper;

    @InjectMocks
    private RestaurantHandler restaurantHandler;

    private RestaurantRequestDto restaurantRequest;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        restaurantRequest = new RestaurantRequestDto(
                "Central 24", "001234567", "100 Main Street", "+573001234567",
                "https://example.com/logo.png", 42L);
        restaurant = Restaurant.builder()
                .name(restaurantRequest.getName())
                .nit(restaurantRequest.getNit())
                .address(restaurantRequest.getAddress())
                .phoneNumber(restaurantRequest.getPhoneNumber())
                .logoUrl(restaurantRequest.getLogoUrl())
                .ownerId(restaurantRequest.getOwnerId())
                .build();
    }

    @Test
    void shouldMapTheDomainPageToHttpResponseDto() {
        var domain = new PaginatedResult<>(
                List.of(new RestaurantSummary(1L, "Bambu", "https://example.com/bambu.png")), 0, 2, 1, 1);
        var response = new PaginatedResponseDto<>(
                List.of(new RestaurantSummaryResponseDto(1L, "Bambu", "https://example.com/bambu.png")), 0, 2, 1, 1);
        when(restaurantServicePort.listRestaurants(0, 2)).thenReturn(domain);
        when(summaryMapper.toResponse(domain)).thenReturn(response);

        assertSame(response, restaurantHandler.listRestaurants(0, 2));
        verify(summaryMapper).toResponse(domain);
    }

    @Test
    void shouldMapRequestAndDelegateRestaurantCreation() {
        when(restaurantRequestMapper.toRestaurant(restaurantRequest)).thenReturn(restaurant);

        restaurantHandler.createRestaurant(restaurantRequest);

        InOrder calls = inOrder(restaurantRequestMapper, restaurantServicePort);
        calls.verify(restaurantRequestMapper).toRestaurant(restaurantRequest);
        calls.verify(restaurantServicePort).createRestaurant(restaurant);
    }

    @ParameterizedTest
    @MethodSource("creationExceptions")
    void shouldPropagateDomainExceptionUnchanged(DomainException expected) {
        when(restaurantRequestMapper.toRestaurant(restaurantRequest)).thenReturn(restaurant);
        doThrow(expected).when(restaurantServicePort).createRestaurant(restaurant);

        DomainException thrown = assertThrows(expected.getClass(),
                () -> restaurantHandler.createRestaurant(restaurantRequest));

        assertSame(expected, thrown);
        verify(restaurantRequestMapper).toRestaurant(restaurantRequest);
        verify(restaurantServicePort).createRestaurant(restaurant);
    }

    static Stream<DomainException> creationExceptions() {
        return Stream.of(new RestaurantAlreadyExistsException(), new InvalidOwnerRoleException());
    }
}
