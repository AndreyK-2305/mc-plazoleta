package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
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

import java.util.Arrays;
import java.util.List;
import java.util.Map;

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
}
