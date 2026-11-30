package com.pragma.plazoleta.application.handler;

import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.domain.model.OrderStatus;

public interface IOrderHandler {

    OrderResponseDto createOrder(OrderRequestDto request, Long customerId);

    PaginatedResponseDto<OrderDetailResponseDto> listOrders(Long employeeId, OrderStatus status, int page, int size);

    void assignOrder(Long orderId, Long employeeId);

    void markOrderAsReady(Long orderId, Long employeeId);
}
