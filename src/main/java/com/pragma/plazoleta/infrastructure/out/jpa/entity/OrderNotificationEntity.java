package com.pragma.plazoleta.infrastructure.out.jpa.entity;

import com.pragma.plazoleta.domain.model.OrderNotificationStatus;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderNotificationEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "notification_id", length = 36)
    private UUID notificationId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "order_id",
            nullable = false,
            unique = true
    )
    private OrderEntity order;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "encrypted_pin", length = 128)
    private byte[] encryptedPin;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private OrderNotificationStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "lease_token", length = 36)
    private UUID leaseToken;

    @Column(name = "lease_until")
    private Instant leaseUntil;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "provider_message_id", length = 64)
    private String providerMessageId;

    public OrderNotificationEntity(
            OrderEntity order,
            byte[] encryptedPin,
            Instant createdAt
    ) {

        this.notificationId = UUID.randomUUID();

        this.order = order;

        this.encryptedPin = encryptedPin.clone();

        this.status = OrderNotificationStatus.PENDING;

        this.attempts = 0;

        this.createdAt = createdAt;

        this.nextAttemptAt = createdAt;
    }

    public byte[] getEncryptedPin() {
        return encryptedPin == null
                ? null
                : encryptedPin.clone();
    }

    public void claim(
            UUID leaseToken,
            Instant leaseUntil
    ) {

        this.status = OrderNotificationStatus.PROCESSING;

        this.leaseToken = leaseToken;

        this.leaseUntil = leaseUntil;

        this.nextAttemptAt = null;

        this.attempts++;
    }

    public boolean isClaimedBy(UUID leaseToken) {

        return this.status == OrderNotificationStatus.PROCESSING
                && leaseToken != null
                && leaseToken.equals(this.leaseToken);
    }

    public void markSent(
            String providerMessageId,
            Instant sentAt
    ) {

        this.status = OrderNotificationStatus.SENT;

        this.providerMessageId = providerMessageId;

        this.sentAt = sentAt;

        this.encryptedPin = null;

        this.nextAttemptAt = null;

        clearLease();
    }

    public void markFailed(Instant nextAttemptAt) {

        if (nextAttemptAt == null) {

            this.status = OrderNotificationStatus.FAILED;

        } else {

            this.status = OrderNotificationStatus.PENDING;
        }

        this.nextAttemptAt = nextAttemptAt;

        clearLease();
    }

    private void clearLease() {

        this.leaseToken = null;

        this.leaseUntil = null;
    }
}