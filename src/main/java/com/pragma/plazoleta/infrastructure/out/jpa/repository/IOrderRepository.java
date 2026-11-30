package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

import java.util.Collection;
import java.util.List;

public interface IOrderRepository extends JpaRepository<OrderEntity, Long> {

    boolean existsByCustomerIdAndStatusIn(Long customerId, Collection<OrderStatus> statuses);

    Page<OrderEntity> findByRestaurantIdAndStatus(Long restaurantId, OrderStatus status, Pageable pageable);

    long countByRestaurantIdAndStatus(Long restaurantId, OrderStatus status);

    @Query(value = """
            SELECT o.* FROM orders o
            WHERE o.restaurant_id = :restaurantId AND o.status = :status
            ORDER BY o.created_at ASC, o.id ASC
            LIMIT :size OFFSET :offset
            """, nativeQuery = true)
    List<OrderEntity> findOrderWindow(@Param("restaurantId") Long restaurantId, @Param("status") String status,
                                      @Param("offset") long offset, @Param("size") int size);

    @Query("""
            SELECT item.order.id AS orderId, item.dish.id AS dishId, item.quantity AS quantity
            FROM OrderItemEntity item WHERE item.order.id IN :orderIds
            ORDER BY item.order.id ASC, item.dish.id ASC
            """)
    List<OrderItemRow> findItemsByOrderIds(@Param("orderIds") Collection<Long> orderIds);

    interface OrderItemRow {
        Long getOrderId();

        Long getDishId();

        int getQuantity();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o FROM OrderEntity o
        WHERE o.id = :orderId
        AND o.restaurant.id = :restaurantId
        """)
    Optional<OrderEntity> findByIdAndRestaurantIdForUpdate(
            @Param("orderId") Long orderId,
            @Param("restaurantId") Long restaurantId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o FROM OrderEntity o
        WHERE o.id = :orderId
        AND o.customerId = :customerId
        """)
    Optional<OrderEntity> findByIdAndCustomerIdForUpdate(
            @Param("orderId") Long orderId,
            @Param("customerId") Long customerId
    );
}
