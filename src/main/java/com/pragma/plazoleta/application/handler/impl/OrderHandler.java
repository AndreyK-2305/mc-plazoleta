package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.handler.IOrderHandler;
import com.pragma.plazoleta.application.mapper.IOrderDetailResponseMapper;
import com.pragma.plazoleta.application.mapper.IOrderRequestMapper;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.application.dto.request.DeliverOrderRequestDto;
import com.pragma.plazoleta.domain.model.DeliveryResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderHandler implements IOrderHandler {

    private final IOrderServicePort orderServicePort;
    private final IOrderRequestMapper orderRequestMapper;
    private final IOrderDetailResponseMapper orderDetailResponseMapper;

    @Override
    public OrderResponseDto createOrder(OrderRequestDto request, Long customerId) {
        List<OrderItem> items = orderRequestMapper.toOrderItems(request.getItems());
        Long orderId = orderServicePort.createOrder(customerId, request.getRestaurantId(), items);
        return new OrderResponseDto(orderId);
    }

    @Override
    public PaginatedResponseDto<OrderDetailResponseDto> listOrders(Long employeeId, OrderStatus status, int page, int size) {
        return orderDetailResponseMapper.toResponse(orderServicePort.listOrders(employeeId, status, page, size));
    }

    @Override
    public void assignOrder(Long orderId, Long employeeId) {
        orderServicePort.assignOrder(orderId, employeeId);
    }

    @Override
    public void markOrderAsReady(
            Long orderId,
            Long employeeId
    ) {

        orderServicePort.markOrderAsReady(
                orderId,
                employeeId
        );
    }

    @Override
    public DeliveryResult deliverOrder(
            Long orderId,
            Long employeeId,
            DeliverOrderRequestDto request
    ) {

        return orderServicePort.deliverOrder(
                orderId,
                employeeId,
                request.pin()
        );
    }

    @Override
    public void cancelOrder(
            Long orderId,
            Long customerId
    ) {

        orderServicePort.cancelOrder(
                orderId,
                customerId
        );
    }
}
