package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.response.DishSummaryResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.mapper.IDishRequestMapper;
import com.pragma.plazoleta.application.mapper.IDishSummaryResponseMapper;
import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DishListingHandlerTest {

    @Mock
    private IDishServicePort dishServicePort;

    @Mock
    private IDishRequestMapper dishRequestMapper;

    private DishHandler dishHandler;

    @BeforeEach
    void setUp() {

        IDishSummaryResponseMapper responseMapper =
                Mappers.getMapper(IDishSummaryResponseMapper.class);

        dishHandler = new DishHandler(
                dishServicePort,
                dishRequestMapper,
                responseMapper
        );
    }

    @Test
    void shouldMapDomainResultToResponseDto() {

        DishSummary dish = new DishSummary(
                7L,
                "Hamburger",
                15000,
                "Classic hamburger",
                "https://example.com/hamburger.png",
                2L
        );

        PaginatedResult<DishSummary> domainResult =
                new PaginatedResult<>(List.of(dish), 0, 10, 1, 1);

        when(dishServicePort.listDishes(1L, 2L, 0, 10))
                .thenReturn(domainResult);

        PaginatedResponseDto<DishSummaryResponseDto> result =
                dishHandler.listDishes(1L, 2L, 0, 10);

        DishSummaryResponseDto dto = result.content().getFirst();

        assertEquals(7L, dto.id());
        assertEquals("Hamburger", dto.name());
        assertEquals(15000, dto.price());
        assertEquals("Classic hamburger", dto.description());
        assertEquals("https://example.com/hamburger.png", dto.imageUrl());
        assertEquals(2L, dto.categoryId());

        assertEquals(0, result.page());
        assertEquals(10, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());

        verify(dishServicePort).listDishes(1L, 2L, 0, 10);
        verifyNoInteractions(dishRequestMapper);
    }

    @Test
    void shouldMapEmptyPage() {

        PaginatedResult<DishSummary> empty =
                new PaginatedResult<>(List.of(), 5, 10, 1, 1);

        when(dishServicePort.listDishes(1L, null, 5, 10))
                .thenReturn(empty);

        var result = dishHandler.listDishes(1L, null, 5, 10);

        assertTrue(result.content().isEmpty());
        assertEquals(5, result.page());
        assertEquals(10, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
    }

    @Test
    void shouldPropagateDomainException() {

        RestaurantNotFoundException failure =
                new RestaurantNotFoundException();

        when(dishServicePort.listDishes(99L, null, 0, 10))
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        RestaurantNotFoundException.class,
                        () -> dishHandler.listDishes(99L, null, 0, 10)
                )
        );

        verifyNoInteractions(dishRequestMapper);
    }
}