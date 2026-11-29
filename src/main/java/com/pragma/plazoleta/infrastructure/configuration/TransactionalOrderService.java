package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.usecase.OrderUseCase;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public class TransactionalOrderService implements IOrderServicePort {

    private final OrderUseCase orderUseCase;

    public TransactionalOrderService(OrderUseCase orderUseCase) {
        this.orderUseCase = orderUseCase;
    }

    @Override
    @Transactional
    public Long createOrder(Long customerId, Long restaurantId, List<OrderItem> items) {
        return orderUseCase.createOrder(customerId, restaurantId, items);
    }
}
