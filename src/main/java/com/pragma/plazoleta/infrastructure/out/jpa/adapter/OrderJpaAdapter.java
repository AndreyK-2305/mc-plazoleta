package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderOutboxEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IOrderEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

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
