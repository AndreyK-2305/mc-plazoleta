package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.exception.OrderEmployeeMismatchException;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Getter
public final class Order {

    private final Long id;
    private final Long customerId;
    private final Long restaurantId;
    private final Long employeeId;
    private final Instant createdAt;
    private final OrderStatus status;
    private final List<OrderItem> items;

    @Builder(access = AccessLevel.PRIVATE)
    private Order(Long id, Long customerId, Long restaurantId, Long employeeId, Instant createdAt,
                  OrderStatus status, List<OrderItem> items) {
        validateRequest(customerId, restaurantId, items);
        this.id = id;
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.employeeId = employeeId;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Objects.requireNonNull(status);
        this.items = List.copyOf(items);
    }

    public static Order create(Long customerId, Long restaurantId, Instant createdAt, List<OrderItem> items) {
        return builder()
                .customerId(customerId)
                .restaurantId(restaurantId)
                .createdAt(createdAt)
                .status(OrderStatus.PENDING)
                .items(items)
                .build();
    }

    public static Order restore(Long id, Long customerId, Long restaurantId, Long employeeId, Instant createdAt,
                                OrderStatus status, List<OrderItem> items) {
        if (id == null || id <= 0) {
            throw new InvalidOrderException("Persisted order ID must be positive");
        }
        return builder()
                .id(id)
                .customerId(customerId)
                .restaurantId(restaurantId)
                .employeeId(employeeId)
                .createdAt(createdAt)
                .status(status)
                .items(items)
                .build();
    }

    public static void validateRequest(Long customerId, Long restaurantId, List<OrderItem> items) {
        if (customerId == null || customerId <= 0) {
            throw new InvalidOrderException("Customer ID must be positive");
        }
        if (restaurantId == null || restaurantId <= 0) {
            throw new InvalidOrderException("Restaurant ID must be positive");
        }
        if (items == null || items.isEmpty()) {
            throw new InvalidOrderException("Order must contain at least one dish");
        }

        Set<Long> dishIds = new HashSet<>();
        for (OrderItem item : items) {
            if (item == null) {
                throw new InvalidOrderException("Order items must not be null");
            }
            if (!dishIds.add(item.dishId())) {
                throw new InvalidOrderException("Order must contain only one item per dish");
            }
        }
    }

    public Order assignTo(Long employeeId) {

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    "Employee ID must be positive"
            );
        }

        if (this.status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException(
                    "Only pending orders can be assigned"
            );
        }

        if (this.employeeId != null) {
            throw new InvalidOrderStateException(
                    "Order already has an assigned employee"
            );
        }

        return Order.restore(
                this.id,
                this.customerId,
                this.restaurantId,
                employeeId,
                this.createdAt,
                OrderStatus.IN_PREPARATION,
                this.items
        );
    }

    public Order markAsReady(Long employeeId) {

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    "Employee ID must be positive"
            );
        }

        if (this.status != OrderStatus.IN_PREPARATION) {
            throw new InvalidOrderStateException(
                    "Only orders in preparation can be marked as ready"
            );
        }

        if (!employeeId.equals(this.employeeId)) {
            throw new OrderEmployeeMismatchException();
        }

        return Order.restore(
                this.id,
                this.customerId,
                this.restaurantId,
                this.employeeId,
                this.createdAt,
                OrderStatus.READY,
                this.items
        );
    }

    public Order markAsDelivered(Long employeeId) {

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    "Employee ID must be positive"
            );
        }

        if (this.status != OrderStatus.READY) {
            throw new InvalidOrderStateException(
                    "Only ready orders can be delivered"
            );
        }

        if (!employeeId.equals(this.employeeId)) {
            throw new OrderEmployeeMismatchException();
        }

        return Order.restore(
                this.id,
                this.customerId,
                this.restaurantId,
                this.employeeId,
                this.createdAt,
                OrderStatus.DELIVERED,
                this.items
        );
    }

    public Order cancel(Long customerId) {

        if (customerId == null || customerId <= 0) {
            throw new InvalidOrderException(
                    "Customer ID must be positive"
            );
        }

        if (!customerId.equals(this.customerId)) {
            throw new OrderNotFoundException();
        }

        if (this.status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException(
                    "Lo sentimos, tu pedido ya está en preparación y no puede cancelarse"
            );
        }

        return Order.restore(
                this.id,
                this.customerId,
                this.restaurantId,
                this.employeeId,
                this.createdAt,
                OrderStatus.CANCELLED,
                this.items
        );
    }
}
