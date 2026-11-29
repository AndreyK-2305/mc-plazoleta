package com.pragma.plazoleta.application.dto.response;

import com.pragma.plazoleta.domain.model.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

public record OrderDetailResponseDto(
        Long id,
        Long customerId,
        Long restaurantId,
        @Schema(nullable = true) Long employeeId,
        Instant createdAt,
        OrderStatus status,
        List<OrderItemResponseDto> items
) {
}
