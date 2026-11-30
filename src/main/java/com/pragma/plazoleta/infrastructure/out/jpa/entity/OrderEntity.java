package com.pragma.plazoleta.infrastructure.out.jpa.entity;

import com.pragma.plazoleta.domain.model.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@DynamicUpdate
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private RestaurantEntity restaurant;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private OrderStatus status;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    private List<OrderItemEntity> items = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "delivery_pin_hash", length = 64)
    private String deliveryPinHash;

    @Column(name = "delivery_pin_failed_attempts", nullable = false)
    private int deliveryPinFailedAttempts;

    @Column(name = "delivery_pin_locked_until")
    private Instant deliveryPinLockedUntil;

    public OrderEntity(Long customerId, RestaurantEntity restaurant, Long employeeId, Instant createdAt,
                       OrderStatus status) {
        this.customerId = customerId;
        this.restaurant = restaurant;
        this.employeeId = employeeId;
        this.createdAt = createdAt;
        this.status = status;
    }

    public List<OrderItemEntity> getItems() {
        return Collections.unmodifiableList(items);
    }

    public void addItem(DishEntity dish, int quantity) {
        items.add(new OrderItemEntity(this, dish, quantity));
    }

    public void applyTransition(
            Long employeeId,
            OrderStatus status
    ) {
        this.employeeId = employeeId;
        this.status = status;
    }

    public void registerDeliveryPinHash(String deliveryPinHash) {
        this.deliveryPinHash = deliveryPinHash;
    }

    public void registerDeliveryPinFailure(
            int failedAttempts,
            Instant lockedUntil
    ) {

        this.deliveryPinFailedAttempts = failedAttempts;
        this.deliveryPinLockedUntil = lockedUntil;
    }

    public void clearDeliveryPin() {

        this.deliveryPinHash = null;
        this.deliveryPinFailedAttempts = 0;
        this.deliveryPinLockedUntil = null;
    }
}
