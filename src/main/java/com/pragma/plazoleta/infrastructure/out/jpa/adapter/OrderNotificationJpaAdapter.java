package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.model.ClaimedOrderNotification;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderNotificationEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderNotificationRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor
public class OrderNotificationJpaAdapter
        implements IOrderNotificationPersistencePort {

    private final IOrderNotificationRepository repository;

    @Override
    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public Optional<ClaimedOrderNotification> claimNext(
            Instant now,
            Instant leaseUntil,
            int maxAttempts
    ) {

        Optional<OrderNotificationEntity> result =
                repository.findNextForUpdate(now);

        if (result.isEmpty()) {
            return Optional.empty();
        }

        OrderNotificationEntity notification = result.get();

        if (notification.getAttempts() >= maxAttempts) {

            notification.markFailed(null);

            return Optional.empty();
        }

        UUID leaseToken = UUID.randomUUID();

        notification.claim(
                leaseToken,
                leaseUntil.truncatedTo(ChronoUnit.MICROS)
        );

        return Optional.of(
                new ClaimedOrderNotification(
                        notification.getNotificationId(),
                        notification.getOrder().getId(),
                        notification.getOrder().getCustomerId(),
                        notification.getEncryptedPin(),
                        leaseToken,
                        notification.getAttempts()
                )
        );
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSent(
            UUID notificationId,
            UUID leaseToken,
            String providerMessageId,
            Instant sentAt
    ) {

        Optional<OrderNotificationEntity> result =
                repository.findByIdForUpdate(notificationId);

        if (result.isEmpty()) {
            return false;
        }

        OrderNotificationEntity notification = result.get();

        if (!notification.isClaimedBy(leaseToken)) {
            return false;
        }

        notification.markSent(
                providerMessageId,
                sentAt.truncatedTo(ChronoUnit.MICROS)
        );

        return true;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markFailed(
            UUID notificationId,
            UUID leaseToken,
            Instant nextAttemptAt
    ) {

        Optional<OrderNotificationEntity> result =
                repository.findByIdForUpdate(notificationId);

        if (result.isEmpty()) {
            return false;
        }

        OrderNotificationEntity notification = result.get();

        if (!notification.isClaimedBy(leaseToken)) {
            return false;
        }

        notification.markFailed(
                nextAttemptAt == null
                        ? null
                        : nextAttemptAt.truncatedTo(ChronoUnit.MICROS)
        );

        return true;
    }
}