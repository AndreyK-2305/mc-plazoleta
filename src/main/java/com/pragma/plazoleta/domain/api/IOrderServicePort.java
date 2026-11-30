package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.DeliveryResult;

import java.util.List;

public interface IOrderServicePort {

    Long createOrder(Long customerId, Long restaurantId, List<OrderItem> items);

    PaginatedResult<Order> listOrders(Long employeeId, OrderStatus status, int page, int size);

    void assignOrder(Long orderId, Long employeeId);

    void markOrderAsReady(Long orderId, Long employeeId);

    DeliveryResult deliverOrder(
            Long orderId,
            Long employeeId,
            String pin
    );

    void cancelOrder(Long orderId, Long customerId);
}
