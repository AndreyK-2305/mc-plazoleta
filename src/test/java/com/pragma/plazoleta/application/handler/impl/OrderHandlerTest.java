package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.OrderItemRequestDto;
import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.mapper.IOrderDetailResponseMapper;
import com.pragma.plazoleta.application.mapper.IOrderRequestMapper;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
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

    @Test
    void shouldDelegateAssignment() {
        handler.assignOrder(42L, 5L);
        org.mockito.Mockito.verify(orderServicePort).assignOrder(42L, 5L);
    }

    private final List<OrderItemRequestDto> requestedItems = List.of(new OrderItemRequestDto(5L, 2));
    private final OrderRequestDto request = new OrderRequestDto(7L, requestedItems);
    private final List<OrderItem> items = List.of(new OrderItem(5L, 2));

    @Mock private IOrderServicePort orderServicePort;
    @Mock private IOrderRequestMapper mapper;
    @Mock private IOrderDetailResponseMapper detailMapper;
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

    @Test
    void shouldDelegateListingAndMapTheFilteredPage() {
        PaginatedResult<Order> page = new PaginatedResult<>(List.of(), 5, 10, 7, 1);
        PaginatedResponseDto<OrderDetailResponseDto> response = new PaginatedResponseDto<>(List.of(), 5, 10, 7, 1);
        when(orderServicePort.listOrders(11L, OrderStatus.DELIVERED, 5, 10)).thenReturn(page);
        when(detailMapper.toResponse(page)).thenReturn(response);

        assertSame(response, handler.listOrders(11L, OrderStatus.DELIVERED, 5, 10));

        var calls = inOrder(orderServicePort, detailMapper);
        calls.verify(orderServicePort).listOrders(11L, OrderStatus.DELIVERED, 5, 10);
        calls.verify(detailMapper).toResponse(page);
        calls.verifyNoMoreInteractions();
    }
}
