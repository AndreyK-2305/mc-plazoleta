package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.OrderTraceability;
import com.pragma.plazoleta.domain.model.RestaurantEfficiency;

public interface IOrderTraceabilityServicePort {
    RestaurantEfficiency getEfficiency(long restaurantId, long ownerId);

    OrderTraceability getOrderTraceability(long orderId, long customerId);
}
