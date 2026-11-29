package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.OrderItemRequestDto;
import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.mapper.IOrderRequestMapper;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.OrderItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderHandlerTest {

    private final List<OrderItemRequestDto> requestedItems = List.of(new OrderItemRequestDto(5L, 2));
    private final OrderRequestDto request = new OrderRequestDto(7L, requestedItems);
    private final List<OrderItem> items = List.of(new OrderItem(5L, 2));

    @Mock private IOrderServicePort orderServicePort;
    @Mock private IOrderRequestMapper mapper;
    @InjectMocks private OrderHandler handler;

    @Test
    void shouldDelegateWithAuthenticatedCustomerAndReturnGeneratedId() {
        when(mapper.toOrderItems(requestedItems)).thenReturn(items);
        when(orderServicePort.createOrder(11L, 7L, items)).thenReturn(21L);

        assertEquals(new OrderResponseDto(21L), handler.createOrder(request, 11L));

        verifyDelegation();
    }

    @Test
    void shouldPropagateTheOriginalDomainException() {
        var conflict = new ActiveOrderAlreadyExistsException();
        when(mapper.toOrderItems(requestedItems)).thenReturn(items);
        when(orderServicePort.createOrder(11L, 7L, items)).thenThrow(conflict);

        assertSame(conflict, assertThrows(ActiveOrderAlreadyExistsException.class, () -> handler.createOrder(request, 11L)));

        verifyDelegation();
    }

    private void verifyDelegation() {
        var calls = inOrder(mapper, orderServicePort);
        calls.verify(mapper).toOrderItems(requestedItems);
        calls.verify(orderServicePort).createOrder(11L, 7L, items);
        calls.verifyNoMoreInteractions();
    }
}
