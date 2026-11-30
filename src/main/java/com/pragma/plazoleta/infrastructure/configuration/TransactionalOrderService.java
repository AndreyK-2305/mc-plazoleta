package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.usecase.OrderUseCase;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.pragma.plazoleta.domain.model.DeliveryResult;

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

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaginatedResult<Order> listOrders(Long employeeId, OrderStatus status, int page, int size) {
        return orderUseCase.listOrders(employeeId, status, page, size);
    }

    @Override
    @Transactional
    public void assignOrder(Long orderId, Long employeeId) {
        orderUseCase.assignOrder(orderId, employeeId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void markOrderAsReady(
            Long orderId,
            Long employeeId
    ) {

        orderUseCase.markOrderAsReady(
                orderId,
                employeeId
        );
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DeliveryResult deliverOrder(
            Long orderId,
            Long employeeId,
            String pin
    ) {

        return orderUseCase.deliverOrder(
                orderId,
                employeeId,
                pin
        );
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancelOrder(
            Long orderId,
            Long customerId
    ) {

        orderUseCase.cancelOrder(
                orderId,
                customerId
        );
    }
}
