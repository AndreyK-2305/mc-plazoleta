package com.pragma.plazoleta.infrastructure.out.feign.dto;

import java.time.Instant;

public record TraceabilityEventRequestDto(
        String eventId,
        Long orderId,
        Long customerId,
        String customerEmail,
        Long restaurantId,
        Instant occurredAt,
        String previousStatus,
        String newStatus,
        Long employeeId,
        String employeeEmail
) {
}