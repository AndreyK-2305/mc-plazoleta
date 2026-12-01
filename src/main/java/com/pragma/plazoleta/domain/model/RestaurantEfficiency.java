package com.pragma.plazoleta.domain.model;

import java.time.Instant;
import java.util.List;

public record RestaurantEfficiency(
        Long restaurantId, Long totalDeliveredOrders, Double averageOrderDurationSeconds,
        List<Order> orders, List<Employee> employees
) {
    public record Order(Long orderId, OrderStatus status, Long employeeId, List<Transition> transitions,
                        Long totalDurationSeconds, Long preparationDurationSeconds) {
    }

    public record Transition(OrderStatus previousStatus, OrderStatus newStatus, Instant occurredAt) {
    }

    public record Employee(Long employeeId, String employeeEmail, Long deliveredOrders,
                           Double averageOrderDurationSeconds, Double averagePreparationDurationSeconds) {
    }
}
