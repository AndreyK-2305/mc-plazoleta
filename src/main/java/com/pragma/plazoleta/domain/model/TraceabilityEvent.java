package com.pragma.plazoleta.domain.model;

import java.time.Instant;

public record TraceabilityEvent(
        String eventId,
        Long orderId,
        Long customerId,
        String customerEmail,
        Long restaurantId,
        Instant occurredAt,
        OrderStatus previousStatus,
        OrderStatus newStatus,
        Long employeeId,
        String employeeEmail
) {
}