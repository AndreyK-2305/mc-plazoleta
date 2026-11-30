package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.ClaimedOrderNotification;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IOrderNotificationPersistencePort {

    Optional<ClaimedOrderNotification> claimNext(
            Instant now,
            Instant leaseUntil,
            int maxAttempts
    );

    boolean markSent(
            UUID notificationId,
            UUID leaseToken,
            String providerMessageId,
            Instant sentAt
    );

    boolean markFailed(
            UUID notificationId,
            UUID leaseToken,
            Instant nextAttemptAt
    );
}