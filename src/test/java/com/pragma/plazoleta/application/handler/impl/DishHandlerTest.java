package com.pragma.plazoleta.application.handler.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.dto.request.DishUpdateRequestDto;
import com.pragma.plazoleta.application.mapper.IDishRequestMapper;
import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.application.mapper.IDishSummaryResponseMapper;
import com.pragma.plazoleta.domain.model.Dish;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DishHandlerTest {

    private final DishRequestDto request = new DishRequestDto("Hamburger", 15000, "Classic hamburger",
            "https://example.com/hamburger.png", 1L, 2L);
    private final Dish dish = Dish.builder()
            .name("Hamburger")
            .price(15000)
            .description("Classic hamburger")
            .imageUrl("https://example.com/hamburger.png")
            .restaurantId(1L)
            .categoryId(2L)
            .build();

    @Mock
    private IDishRequestMapper mapper;

    @Mock
    private IDishServicePort servicePort;

    @Mock
    private IDishSummaryResponseMapper dishSummaryResponseMapper;

    @InjectMocks
    private DishHandler handler;

    @Test
    void shouldDelegatePartialUpdateWithoutUsingCreationMapper() throws Exception {
        DishUpdateRequestDto update = new ObjectMapper().readValue("{\"price\":20000}", DishUpdateRequestDto.class);

        handler.updateDish(7L, update, 11L);

        verify(servicePort).updateDish(7L, 20000, null, 11L);
        verifyNoMoreInteractions(servicePort);
        verifyNoInteractions(mapper);
    }

    @Test
    void shouldPropagateUpdateFailure() throws Exception {
        DishUpdateRequestDto update = new ObjectMapper().readValue(
                "{\"description\":\"New description\"}", DishUpdateRequestDto.class);
        DishNotFoundException failure = new DishNotFoundException();
        doThrow(failure).when(servicePort).updateDish(7L, null, "New description", 11L);

        assertSame(failure, assertThrows(DishNotFoundException.class, () -> handler.updateDish(7L, update, 11L)));

        verify(servicePort).updateDish(7L, null, "New description", 11L);
        verifyNoMoreInteractions(servicePort);
        verifyNoInteractions(mapper);
    }

    @Test
    void shouldMapRequestAndDelegateToDomain() {
        when(mapper.toDish(request)).thenReturn(dish);

        handler.createDish(request, 11L);

        InOrder interactions = inOrder(mapper, servicePort);
        interactions.verify(mapper).toDish(request);
        interactions.verify(servicePort).createDish(dish, 11L);
        verifyNoMoreInteractions(mapper, servicePort);
    }

    @Test
    void shouldPropagateDomainFailureWithoutFurtherOperations() {
        CategoryNotFoundException failure = new CategoryNotFoundException();
        when(mapper.toDish(request)).thenReturn(dish);
        doThrow(failure).when(servicePort).createDish(dish, 11L);

        assertSame(failure, assertThrows(CategoryNotFoundException.class, () -> handler.createDish(request, 11L)));

        verify(mapper).toDish(request);
        verify(servicePort).createDish(dish, 11L);
        verifyNoMoreInteractions(mapper, servicePort);
    }

    @Test
    void shouldPropagateMappingFailureWithoutInvokingDomain() {
        IllegalStateException failure = new IllegalStateException("Mapping failed");
        when(mapper.toDish(request)).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> handler.createDish(request, 11L)));

        verify(mapper).toDish(request);
        verifyNoMoreInteractions(mapper);
        verifyNoInteractions(servicePort);
    }
}
