package com.pragma.plazoleta.domain.model;

import java.util.List;

public record OrderTraceability(Long orderId, OrderStatus status, List<RestaurantEfficiency.Transition> transitions) {
}
