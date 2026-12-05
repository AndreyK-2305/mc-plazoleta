package com.pragma.plazoleta.infrastructure.constants;

import com.pragma.plazoleta.domain.model.OrderStatus;
import java.util.Arrays;
import java.util.List;

public final class PersistenceConstants {

    public static final int MYSQL_DUPLICATE_KEY = 1062;
    public static final String ACTIVE_CUSTOMER_CONSTRAINT = "uk_orders_active_customer";
    public static final List<OrderStatus> ACTIVE_STATUSES = Arrays.stream(OrderStatus.values())
            .filter(OrderStatus::isActive).toList();
    public static final String NIT_UNIQUE_CONSTRAINT = "uk_restaurants_nit";

    private PersistenceConstants() {
    }
}
