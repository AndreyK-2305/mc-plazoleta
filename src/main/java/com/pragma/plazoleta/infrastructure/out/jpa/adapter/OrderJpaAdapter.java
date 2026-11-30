package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.DeliveryPinState;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderOutboxEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IOrderEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository.OrderItemRow;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderNotificationEntity;

import java.util.Optional;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

@RequiredArgsConstructor
public class OrderJpaAdapter implements IOrderPersistencePort {

    private static final int MYSQL_DUPLICATE_KEY = 1062;
    private static final String ACTIVE_CUSTOMER_CONSTRAINT = "uk_orders_active_customer";
    private static final List<OrderStatus> ACTIVE_STATUSES = Arrays.stream(OrderStatus.values())
            .filter(OrderStatus::isActive).toList();

    private final IOrderRepository orderRepository;
    private final IRestaurantRepository restaurantRepository;
    private final IDishRepository dishRepository;
    private final IOrderEntityMapper orderEntityMapper;
    private final EntityManager entityManager;

    @Override
    public boolean existsActiveOrderByCustomerId(Long customerId) {
        return orderRepository.existsByCustomerIdAndStatusIn(customerId, ACTIVE_STATUSES);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Long saveOrder(Order order) {
        OrderEntity entity = orderEntityMapper.toEntity(order, restaurantRepository.getReferenceById(order.getRestaurantId()));
        for (OrderItem item : order.getItems()) {
            entity.addItem(dishRepository.getReferenceById(item.dishId()), item.quantity());
        }

        OrderEntity saved;
        try {
            saved = orderRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException exception) {
            if (isActiveCustomerConflict(exception)) {
                throw new ActiveOrderAlreadyExistsException();
            }
            throw exception;
        }

        entityManager.persist(new OrderOutboxEntity(saved));
        orderRepository.flush();
        return saved.getId();
    }

    @Override
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public PaginatedResult<Order> listOrders(Long restaurantId, OrderStatus status, int page, int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by("createdAt", "id").ascending());
        Page<OrderEntity> headers = request.getOffset() <= Integer.MAX_VALUE
                ? orderRepository.findByRestaurantIdAndStatus(restaurantId, status, request)
                : findWithLargeOffset(restaurantId, status, request);
        List<Order> content = headers.isEmpty() ? List.of() : restoreOrders(restaurantId, headers.getContent());
        return new PaginatedResult<>(content, headers.getNumber(), headers.getSize(),
                headers.getTotalElements(), headers.getTotalPages());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Order> findByIdAndRestaurantIdForUpdate(
            Long orderId,
            Long restaurantId
    ) {
        return orderRepository
                .findByIdAndRestaurantIdForUpdate(orderId, restaurantId)
                .map(entity ->
                        restoreOrders(
                                restaurantId,
                                List.of(entity)
                        ).getFirst()
                );
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void updateOrder(
            Order order,
            OrderStatus previousStatus
    ) {

        OrderEntity entity = getOrderForTransition(
                order,
                previousStatus
        );

        entity.applyTransition(
                order.getEmployeeId(),
                order.getStatus()
        );

        Instant occurredAt = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        entityManager.persist(
                new OrderOutboxEntity(
                        entity,
                        previousStatus,
                        occurredAt
                )
        );

        orderRepository.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveReadyOrder(
            Order order,
            String deliveryPinHash,
            byte[] encryptedPin,
            Instant occurredAt
    ) {

        if (order.getStatus() != OrderStatus.READY) {
            throw new InvalidOrderStateException(
                    "Order must be ready"
            );
        }

        OrderEntity entity = getOrderForTransition(
                order,
                OrderStatus.IN_PREPARATION
        );

        if (entity.getDeliveryPinHash() != null) {
            throw new InvalidOrderStateException(
                    "Order already has a delivery PIN"
            );
        }

        Instant transitionTime = occurredAt
                .truncatedTo(ChronoUnit.MICROS);

        entity.applyTransition(
                order.getEmployeeId(),
                order.getStatus()
        );

        entity.registerDeliveryPinHash(deliveryPinHash);

        entityManager.persist(
                new OrderOutboxEntity(
                        entity,
                        OrderStatus.IN_PREPARATION,
                        transitionTime
                )
        );

        entityManager.persist(
                new OrderNotificationEntity(
                        entity,
                        encryptedPin,
                        transitionTime
                )
        );

        orderRepository.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DeliveryPinState getDeliveryPinState(Order order) {

        OrderEntity entity = getOrderForTransition(
                order,
                OrderStatus.READY
        );

        return new DeliveryPinState(
                entity.getDeliveryPinHash(),
                entity.getDeliveryPinFailedAttempts(),
                entity.getDeliveryPinLockedUntil()
        );
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveDeliveryPinFailure(
            Order order,
            int failedAttempts,
            Instant lockedUntil
    ) {

        OrderEntity entity = getOrderForTransition(
                order,
                OrderStatus.READY
        );

        entity.registerDeliveryPinFailure(
                failedAttempts,
                lockedUntil
        );

        orderRepository.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveDeliveredOrder(
            Order order,
            Instant occurredAt
    ) {

        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new InvalidOrderStateException(
                    "Order must be delivered"
            );
        }

        OrderEntity entity = getOrderForTransition(
                order,
                OrderStatus.READY
        );

        entity.applyTransition(
                order.getEmployeeId(),
                order.getStatus()
        );

        entity.clearDeliveryPin();
        cancelOutstandingNotifications(order.getId());

        entityManager.persist(
                new OrderOutboxEntity(
                        entity,
                        OrderStatus.READY,
                        occurredAt.truncatedTo(ChronoUnit.MICROS)
                )
        );

        orderRepository.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Order> findByIdAndCustomerIdForUpdate(
            Long orderId,
            Long customerId
    ) {

        return orderRepository
                .findByIdAndCustomerIdForUpdate(orderId, customerId)
                .map(entity ->
                        restoreOrders(
                                entity.getRestaurant().getId(),
                                List.of(entity)
                        ).getFirst()
                );
    }

    private Page<OrderEntity> findWithLargeOffset(Long restaurantId, OrderStatus status, PageRequest request) {
        // JPA's setFirstResult takes an int. MySQL accepts the full offset.
        long total = orderRepository.countByRestaurantIdAndStatus(restaurantId, status);
        long offset = request.getOffset();
        List<OrderEntity> headers = offset < total
                ? orderRepository.findOrderWindow(restaurantId, status.name(), offset, request.getPageSize())
                : List.of();
        return new PageImpl<>(headers, request, total);
    }

    private List<Order> restoreOrders(Long restaurantId, List<OrderEntity> headers) {
        List<Long> orderIds = headers.stream().map(OrderEntity::getId).toList();
        Map<Long, List<OrderItem>> itemsByOrder = orderRepository.findItemsByOrderIds(orderIds).stream()
                .collect(groupingBy(OrderItemRow::getOrderId,
                        mapping(row -> new OrderItem(row.getDishId(), row.getQuantity()), toList())));
        return headers.stream()
                .map(header -> Order.restore(header.getId(), header.getCustomerId(), restaurantId, header.getEmployeeId(),
                        header.getCreatedAt(), header.getStatus(), itemsByOrder.getOrDefault(header.getId(), List.of())))
                .toList();
    }

    private static boolean isActiveCustomerConflict(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                String constraint = violation.getConstraintName();
                return ACTIVE_CUSTOMER_CONSTRAINT.equals(constraint)
                        || ("orders." + ACTIVE_CUSTOMER_CONSTRAINT).equals(constraint);
            }
        }
        return false;
    }

    private OrderEntity getOrderForTransition(
            Order order,
            OrderStatus previousStatus
    ) {

        OrderEntity entity = orderRepository
                .findById(order.getId())
                .orElseThrow(OrderNotFoundException::new);

        if (!order.getRestaurantId().equals(
                entity.getRestaurant().getId()
        )) {
            throw new OrderNotFoundException();
        }

        if (entity.getStatus() != previousStatus) {
            throw new InvalidOrderStateException(
                    "Order state has changed"
            );
        }

        return entity;
    }

    private void cancelOutstandingNotifications(Long orderId) {

        entityManager.createNativeQuery("""
            UPDATE order_notifications
            SET status = CASE
                    WHEN status = 'FAILED' THEN 'FAILED'
                    ELSE 'CANCELLED'
                END,
                encrypted_pin = NULL,
                next_attempt_at = NULL,
                lease_token = NULL,
                lease_until = NULL
            WHERE order_id = :orderId
              AND status IN ('PENDING', 'PROCESSING', 'FAILED')
            """)
                .setParameter("orderId", orderId)
                .executeUpdate();
    }
}
