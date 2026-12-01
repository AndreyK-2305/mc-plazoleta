package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.response.OrderTraceabilityResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto;
import com.pragma.plazoleta.application.mapper.ITraceabilityResponseMapper;
import com.pragma.plazoleta.domain.api.IOrderTraceabilityServicePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderTraceabilityHandler {
    private final IOrderTraceabilityServicePort service;
    private final ITraceabilityResponseMapper mapper;

    public RestaurantEfficiencyResponseDto getEfficiency(long restaurantId, long ownerId) {
        return mapper.toResponse(service.getEfficiency(restaurantId, ownerId));
    }

    public OrderTraceabilityResponseDto getOrderTraceability(long orderId, long customerId) {
        return mapper.toResponse(service.getOrderTraceability(orderId, customerId));
    }
}
