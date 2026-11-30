package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.DeliveryPinState;
import java.util.Optional;
import java.time.Instant;

public interface IOrderPersistencePort {

    /** Returns whether the customer has a pending, in-preparation, or ready order at any restaurant. */
    boolean existsActiveOrderByCustomerId(Long customerId);

    Long saveOrder(Order order);

    PaginatedResult<Order> listOrders(Long restaurantId, OrderStatus status, int page, int size);

    Optional<Order> findByIdAndRestaurantIdForUpdate(
            Long orderId,
            Long restaurantId
    );

    Optional<Order> findByIdAndCustomerIdForUpdate(
            Long orderId,
            Long customerId
    );

    void updateOrder(
            Order order,
            OrderStatus previousStatus
    );

    void saveReadyOrder(
            Order order,
            String deliveryPinHash,
            byte[] encryptedPin,
            Instant occurredAt
    );

    DeliveryPinState getDeliveryPinState(Order order);

    void saveDeliveryPinFailure(
            Order order,
            int failedAttempts,
            Instant lockedUntil
    );

    void saveDeliveredOrder(
            Order order,
            Instant occurredAt
    );

}
