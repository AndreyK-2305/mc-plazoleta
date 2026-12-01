package com.pragma.plazoleta.application.dto.response;

import com.pragma.plazoleta.domain.model.OrderStatus;

import java.util.List;

public record OrderTraceabilityResponseDto(
        Long orderId, OrderStatus status, List<RestaurantEfficiencyResponseDto.Transition> transitions
) {
}
