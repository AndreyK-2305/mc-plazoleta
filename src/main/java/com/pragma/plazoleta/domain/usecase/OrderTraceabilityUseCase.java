package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IOrderTraceabilityServicePort;
import com.pragma.plazoleta.domain.exception.InvalidTraceabilityQueryException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantOwnershipException;
import com.pragma.plazoleta.domain.model.OrderTraceability;
import com.pragma.plazoleta.domain.model.RestaurantEfficiency;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.ITraceabilityQueryPort;

public class OrderTraceabilityUseCase implements IOrderTraceabilityServicePort {
    private final IRestaurantPersistencePort restaurants;
    private final ITraceabilityQueryPort traceability;

    public OrderTraceabilityUseCase(IRestaurantPersistencePort restaurants, ITraceabilityQueryPort traceability) {
        this.restaurants = restaurants;
        this.traceability = traceability;
    }

    @Override
    public RestaurantEfficiency getEfficiency(long restaurantId, long ownerId) {
        requirePositive(restaurantId, "Restaurant");
        requirePositive(ownerId, "Owner");
        if (!restaurants.existsByIdAndOwnerId(restaurantId, ownerId)) {
            if (!restaurants.existsById(restaurantId)) {
                throw new RestaurantNotFoundException();
            }
            throw new RestaurantOwnershipException();
        }
        return traceability.getEfficiency(restaurantId);
    }

    @Override
    public OrderTraceability getOrderTraceability(long orderId, long customerId) {
        requirePositive(orderId, "Order");
        requirePositive(customerId, "Customer");
        return traceability.getOrderTraceability(orderId, customerId);
    }

    private static void requirePositive(long id, String subject) {
        if (id <= 0) {
            throw new InvalidTraceabilityQueryException(subject + " ID must be positive");
        }
    }
}
