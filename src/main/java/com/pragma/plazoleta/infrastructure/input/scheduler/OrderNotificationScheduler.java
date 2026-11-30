package com.pragma.plazoleta.infrastructure.input.scheduler;

import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;

@RequiredArgsConstructor
public class OrderNotificationScheduler {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    OrderNotificationScheduler.class
            );

    private final IOrderNotificationServicePort notificationServicePort;

    @Scheduled(
            fixedDelayString = "${orders.notifications.poll-delay-ms:2000}"
    )
    public void processNotifications() {

        try {

            notificationServicePort.processNext();

        } catch (RuntimeException exception) {

            LOGGER.error(
                    "Order notification processing failed: {}",
                    exception.getClass().getSimpleName()
            );
        }
    }
}