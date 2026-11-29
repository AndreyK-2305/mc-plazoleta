package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import java.util.Optional;

public interface IOrderPersistencePort {

    /** Returns whether the customer has a pending, in-preparation, or ready order at any restaurant. */
    boolean existsActiveOrderByCustomerId(Long customerId);

    Long saveOrder(Order order);

    PaginatedResult<Order> listOrders(Long restaurantId, OrderStatus status, int page, int size);

    Optional<Order> findByIdAndRestaurantIdForUpdate(
            Long orderId,
            Long restaurantId
    );

    void updateOrder(
            Order order,
            OrderStatus previousStatus
    );
}
