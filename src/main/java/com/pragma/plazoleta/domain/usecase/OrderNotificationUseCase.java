package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;
import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.domain.model.ClaimedOrderNotification;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class OrderNotificationUseCase
        implements IOrderNotificationServicePort {

    private static final int MAX_ATTEMPTS = 5;

    private static final Duration LEASE_DURATION =
            Duration.ofSeconds(90);

    private static final long INITIAL_RETRY_SECONDS = 30;

    private final IOrderNotificationPersistencePort persistencePort;

    private final IDeliveryPinPort deliveryPinPort;

    private final ICustomerContactPort customerContactPort;

    private final IMessagingServicePort messagingServicePort;

    private final Clock clock;

    public OrderNotificationUseCase(
            IOrderNotificationPersistencePort persistencePort,
            IDeliveryPinPort deliveryPinPort,
            ICustomerContactPort customerContactPort,
            IMessagingServicePort messagingServicePort,
            Clock clock
    ) {

        this.persistencePort = persistencePort;

        this.deliveryPinPort = deliveryPinPort;

        this.customerContactPort = customerContactPort;

        this.messagingServicePort = messagingServicePort;

        this.clock = clock;
    }

    @Override
    public void processNext() {

        Instant now = clock.instant();

        persistencePort.claimNext(
                now,
                now.plus(LEASE_DURATION),
                MAX_ATTEMPTS
        ).ifPresent(this::process);
    }

    private void process(ClaimedOrderNotification notification) {

        String pin;

        try {

            pin = deliveryPinPort.decrypt(
                    notification.orderId(),
                    notification.encryptedPin()
            );

        } catch (IllegalArgumentException | IllegalStateException exception) {

            registerFailure(notification, false);

            return;
        }

        String providerMessageId;

        try {

            String phoneNumber =
                    customerContactPort.getCustomerPhoneNumber(
                            notification.customerId()
                    );

            providerMessageId =
                    messagingServicePort.sendOrderReady(
                            notification.notificationId(),
                            notification.orderId(),
                            phoneNumber,
                            pin
                    );

        } catch (NotificationIntegrationException exception) {

            registerFailure(
                    notification,
                    exception.isRetryable()
            );

            return;

        } catch (RuntimeException exception) {

            registerFailure(notification, true);

            return;
        }

        persistencePort.markSent(
                notification.notificationId(),
                notification.leaseToken(),
                providerMessageId,
                clock.instant()
        );
    }

    private void registerFailure(
            ClaimedOrderNotification notification,
            boolean retryable
    ) {

        Instant nextAttemptAt = null;

        if (retryable
                && notification.attempts() < MAX_ATTEMPTS) {

            long delaySeconds = INITIAL_RETRY_SECONDS
                    * (1L << (notification.attempts() - 1));

            nextAttemptAt = clock.instant()
                    .plusSeconds(delaySeconds);
        }

        persistencePort.markFailed(
                notification.notificationId(),
                notification.leaseToken(),
                nextAttemptAt
        );
    }
}