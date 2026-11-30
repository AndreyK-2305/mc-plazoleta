package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderNotificationEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IOrderNotificationRepository
        extends JpaRepository<OrderNotificationEntity, UUID> {

    @Query(value = """
            SELECT n.*
            FROM order_notifications n
            WHERE (
                n.status = 'PENDING'
                AND n.next_attempt_at <= :now
            )
            OR (
                n.status = 'PROCESSING'
                AND n.lease_until <= :now
            )
            ORDER BY
                CASE
                    WHEN n.status = 'PENDING'
                    THEN n.next_attempt_at
                    ELSE n.lease_until
                END,
                n.notification_id
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<OrderNotificationEntity> findNextForUpdate(
            @Param("now") Instant now
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT n
            FROM OrderNotificationEntity n
            WHERE n.notificationId = :notificationId
            """)
    Optional<OrderNotificationEntity> findByIdForUpdate(
            @Param("notificationId") UUID notificationId
    );
}