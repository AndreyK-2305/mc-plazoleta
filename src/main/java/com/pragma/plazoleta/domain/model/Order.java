package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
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
            throw new InvalidOrderException(DomainErrorMessages.PERSISTED_ORDER_ID_MUST_BE_POSITIVE);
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
            throw new InvalidOrderException(DomainErrorMessages.CUSTOMER_ID_MUST_BE_POSITIVE);
        }
        if (restaurantId == null || restaurantId <= 0) {
            throw new InvalidOrderException(DomainErrorMessages.RESTAURANT_ID_MUST_BE_POSITIVE);
        }
        if (items == null || items.isEmpty()) {
            throw new InvalidOrderException(DomainErrorMessages.ORDER_MUST_CONTAIN_AT_LEAST_ONE_DISH);
        }

        Set<Long> dishIds = new HashSet<>();
        for (OrderItem item : items) {
            if (item == null) {
                throw new InvalidOrderException(DomainErrorMessages.ORDER_ITEMS_MUST_NOT_BE_NULL);
            }
            if (!dishIds.add(item.dishId())) {
                throw new InvalidOrderException(DomainErrorMessages.ORDER_MUST_CONTAIN_ONLY_ONE_ITEM_PER_DISH);
            }
        }
    }

    public Order assignTo(Long employeeId) {

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        if (this.status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.ONLY_PENDING_ORDERS_CAN_BE_ASSIGNED
            );
        }

        if (this.employeeId != null) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.ORDER_ALREADY_HAS_AN_ASSIGNED_EMPLOYEE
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
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        if (this.status != OrderStatus.IN_PREPARATION) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.ONLY_ORDERS_IN_PREPARATION_CAN_BE_MARKED_AS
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
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        if (this.status != OrderStatus.READY) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.ONLY_READY_ORDERS_CAN_BE_DELIVERED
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
                    DomainErrorMessages.CUSTOMER_ID_MUST_BE_POSITIVE
            );
        }

        if (!customerId.equals(this.customerId)) {
            throw new OrderNotFoundException();
        }

        if (this.status != OrderStatus.PENDING) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.LO_SENTIMOS_TU_PEDIDO_YA_ESTA_EN_PREPARACION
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
