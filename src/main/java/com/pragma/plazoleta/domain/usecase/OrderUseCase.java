package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
import com.pragma.plazoleta.domain.constants.OrderPolicyConstants;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.DishRestaurantMismatchException;
import com.pragma.plazoleta.domain.exception.EmployeeRestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.InactiveDishException;
import com.pragma.plazoleta.domain.exception.InvalidOrderListingException;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.model.DeliveryResult;
import com.pragma.plazoleta.domain.model.DeliveryPinState;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;

import java.util.UUID;

import java.time.Instant;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class OrderUseCase implements IOrderServicePort {

    private final IOrderPersistencePort orderPersistencePort;
    private final IRestaurantPersistencePort restaurantPersistencePort;
    private final IDishPersistencePort dishPersistencePort;
    private final IRestaurantEmployeePersistencePort restaurantEmployeePersistencePort;
    private final Clock clock;
    private final ITraceabilityOutboxPort traceabilityOutbox;
    private final IDeliveryPinPort deliveryPinPort;
    public OrderUseCase(
            IOrderPersistencePort orderPersistencePort,
            IRestaurantPersistencePort restaurantPersistencePort,
            IDishPersistencePort dishPersistencePort,
            IRestaurantEmployeePersistencePort restaurantEmployeePersistencePort,
            Clock clock,
            IDeliveryPinPort deliveryPinPort,
            ITraceabilityOutboxPort traceabilityOutbox
    ) {

        this.orderPersistencePort = orderPersistencePort;
        this.restaurantPersistencePort = restaurantPersistencePort;
        this.dishPersistencePort = dishPersistencePort;
        this.restaurantEmployeePersistencePort =
                restaurantEmployeePersistencePort;
        this.clock = clock;
        this.deliveryPinPort = deliveryPinPort;
        this.traceabilityOutbox = traceabilityOutbox;
    }

    @Override
    public Long createOrder(Long customerId, Long restaurantId, List<OrderItem> items) {
        Order.validateRequest(customerId, restaurantId, items);
        List<OrderItem> requestedItems = List.copyOf(items);

        if (orderPersistencePort.existsActiveOrderByCustomerId(customerId)) {
            throw new ActiveOrderAlreadyExistsException();
        }
        if (!restaurantPersistencePort.existsById(restaurantId)) {
            throw new RestaurantNotFoundException();
        }

        validateDishes(restaurantId, requestedItems);
        Order order = Order.create(customerId, restaurantId, clock.instant(), requestedItems);
        Long orderId = orderPersistencePort.saveOrder(order);
        appendTransition(orderId, order, null, order.getCreatedAt());
        return orderId;
    }

    @Override
    public PaginatedResult<Order> listOrders(Long employeeId, OrderStatus status, int page, int size) {
        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderListingException(DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE);
        }
        if (status == null) {
            throw new InvalidOrderListingException(DomainErrorMessages.ORDER_STATUS_IS_REQUIRED);
        }
        if (page < 0) {
            throw new InvalidPaginationException(DomainErrorMessages.PAGE_MUST_BE_GREATER_THAN_OR_EQUAL_TO);
        }
        if (size < 1 || size > 100) {
            throw new InvalidPaginationException(DomainErrorMessages.SIZE_MUST_BE_BETWEEN_1_AND_100);
        }

        Long restaurantId = restaurantEmployeePersistencePort.findRestaurantIdByEmployeeId(employeeId)
                .orElseThrow(EmployeeRestaurantNotFoundException::new);
        return orderPersistencePort.listOrders(restaurantId, status, page, size);
    }

    @Override
    public void assignOrder(Long orderId, Long employeeId) {

        if (orderId == null || orderId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.ORDER_ID_MUST_BE_POSITIVE
            );
        }

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        Long restaurantId = restaurantEmployeePersistencePort
                .findRestaurantIdByEmployeeId(employeeId)
                .orElseThrow(EmployeeRestaurantNotFoundException::new);

        Order order = orderPersistencePort
                .findByIdAndRestaurantIdForUpdate(orderId, restaurantId)
                .orElseThrow(OrderNotFoundException::new);

        Order assignedOrder = order.assignTo(employeeId);

        orderPersistencePort.updateOrder(
                assignedOrder,
                order.getStatus()
        );
        appendTransition(orderId, assignedOrder, order.getStatus(), clock.instant());
    }

    @Override
    public void markOrderAsReady(
            Long orderId,
            Long employeeId
    ) {

        if (orderId == null || orderId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.ORDER_ID_MUST_BE_POSITIVE
            );
        }

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        Long restaurantId = restaurantEmployeePersistencePort
                .findRestaurantIdByEmployeeId(employeeId)
                .orElseThrow(EmployeeRestaurantNotFoundException::new);

        Order order = orderPersistencePort
                .findByIdAndRestaurantIdForUpdate(
                        orderId,
                        restaurantId
                )
                .orElseThrow(OrderNotFoundException::new);

        Order readyOrder = order.markAsReady(employeeId);

        String pin = deliveryPinPort.generate();

        String deliveryPinHash = deliveryPinPort.hash(
                orderId,
                pin
        );

        byte[] encryptedPin = deliveryPinPort.encrypt(
                orderId,
                pin
        );

        Instant now = clock.instant();
        orderPersistencePort.saveReadyOrder(
                readyOrder,
                deliveryPinHash,
                encryptedPin,
                now
        );
        appendTransition(orderId, readyOrder, order.getStatus(), now);
    }

    @Override
    public DeliveryResult deliverOrder(
            Long orderId,
            Long employeeId,
            String pin
    ) {

        if (orderId == null || orderId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.ORDER_ID_MUST_BE_POSITIVE
            );
        }

        if (employeeId == null || employeeId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.EMPLOYEE_ID_MUST_BE_POSITIVE
            );
        }

        if (pin == null || !pin.matches("\\d{6}")) {
            throw new InvalidOrderException(
                    DomainErrorMessages.DELIVERY_PIN_MUST_CONTAIN_SIX_DIGITS
            );
        }

        Long restaurantId = restaurantEmployeePersistencePort
                .findRestaurantIdByEmployeeId(employeeId)
                .orElseThrow(EmployeeRestaurantNotFoundException::new);

        Order order = orderPersistencePort
                .findByIdAndRestaurantIdForUpdate(
                        orderId,
                        restaurantId
                )
                .orElseThrow(OrderNotFoundException::new);

        Order deliveredOrder = order.markAsDelivered(employeeId);

        DeliveryPinState pinState =
                orderPersistencePort.getDeliveryPinState(order);

        if (pinState.hash() == null) {
            throw new InvalidOrderStateException(
                    DomainErrorMessages.ORDER_DOES_NOT_HAVE_A_DELIVERY_PIN
            );
        }

        Instant now = clock.instant();

        if (pinState.lockedUntil() != null
                && now.isBefore(pinState.lockedUntil())) {

            return DeliveryResult.TOO_MANY_ATTEMPTS;
        }

        int failedAttempts = pinState.lockedUntil() != null
                ? 0
                : pinState.failedAttempts();

        if (!deliveryPinPort.matches(
                orderId,
                pin,
                pinState.hash()
        )) {

            failedAttempts++;

            boolean mustLock = failedAttempts >= OrderPolicyConstants.MAX_PIN_ATTEMPTS;

            Instant lockedUntil = mustLock
                    ? now.plus(OrderPolicyConstants.PIN_LOCK_DURATION)
                    : null;

            orderPersistencePort.saveDeliveryPinFailure(
                    order,
                    failedAttempts,
                    lockedUntil
            );

            return mustLock
                    ? DeliveryResult.TOO_MANY_ATTEMPTS
                    : DeliveryResult.INVALID_PIN;
        }

        orderPersistencePort.saveDeliveredOrder(
                deliveredOrder,
                now
        );

        appendTransition(orderId, deliveredOrder, order.getStatus(), now);
        return DeliveryResult.DELIVERED;
    }

    @Override
    public void cancelOrder(
            Long orderId,
            Long customerId
    ) {

        if (orderId == null || orderId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.ORDER_ID_MUST_BE_POSITIVE
            );
        }

        if (customerId == null || customerId <= 0) {
            throw new InvalidOrderException(
                    DomainErrorMessages.CUSTOMER_ID_MUST_BE_POSITIVE
            );
        }

        Order order = orderPersistencePort
                .findByIdAndCustomerIdForUpdate(
                        orderId,
                        customerId
                )
                .orElseThrow(OrderNotFoundException::new);

        Order cancelledOrder = order.cancel(customerId);

        orderPersistencePort.updateOrder(
                cancelledOrder,
                OrderStatus.PENDING
        );
        appendTransition(orderId, cancelledOrder, order.getStatus(), clock.instant());
    }

    private void appendTransition(Long orderId, Order order, OrderStatus previousStatus, Instant occurredAt) {
        traceabilityOutbox.append(new TraceabilityEvent(
                UUID.randomUUID().toString(), orderId, order.getCustomerId(), null,
                order.getRestaurantId(), occurredAt, previousStatus, order.getStatus(),
                order.getEmployeeId(), null
        ));
    }

    private void validateDishes(Long restaurantId, List<OrderItem> items) {
        List<Long> dishIds = items.stream().map(OrderItem::dishId).toList();
        Map<Long, Dish> dishes = dishPersistencePort.findAllByIds(dishIds).stream()
                .collect(Collectors.toMap(Dish::getId, Function.identity()));

        if (!dishes.keySet().containsAll(dishIds)) {
            throw new DishNotFoundException();
        }
        for (Long dishId : dishIds) {
            Dish dish = dishes.get(dishId);
            if (!restaurantId.equals(dish.getRestaurantId())) {
                throw new DishRestaurantMismatchException();
            }
            if (!dish.isActive()) {
                throw new InactiveDishException();
            }
        }
    }
}
