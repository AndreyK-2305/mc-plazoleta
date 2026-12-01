package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.OrderTraceability;
import com.pragma.plazoleta.domain.model.RestaurantEfficiency;

public interface ITraceabilityQueryPort {
    RestaurantEfficiency getEfficiency(long restaurantId);

    OrderTraceability getOrderTraceability(long orderId, long customerId);
}
