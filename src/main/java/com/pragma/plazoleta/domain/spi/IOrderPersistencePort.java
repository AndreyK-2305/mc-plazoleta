package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.Order;

public interface IOrderPersistencePort {

    /** Returns whether the customer has a pending, in-preparation, or ready order at any restaurant. */
    boolean existsActiveOrderByCustomerId(Long customerId);

    Long saveOrder(Order order);
}
