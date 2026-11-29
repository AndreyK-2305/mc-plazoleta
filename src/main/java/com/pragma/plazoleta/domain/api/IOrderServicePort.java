package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.OrderItem;

import java.util.List;

public interface IOrderServicePort {

    Long createOrder(Long customerId, Long restaurantId, List<OrderItem> items);
}
