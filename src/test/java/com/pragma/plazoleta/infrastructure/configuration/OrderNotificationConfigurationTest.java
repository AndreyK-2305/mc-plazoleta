package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;
import com.pragma.plazoleta.infrastructure.input.scheduler.OrderNotificationScheduler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderNotificationConfigurationTest {

    private final OrderNotificationConfiguration configuration =
            new OrderNotificationConfiguration();

    private final IOrderNotificationServicePort service =
            mock(IOrderNotificationServicePort.class);

    @ParameterizedTest
    @CsvSource({
            "'', messaging-token",
            "' ', messaging-token",
            "customer-token, ''",
            "customer-token, ' '",
            "'', ''"
    })
    void shouldRejectMissingCredentials(
            String customerToken,
            String messagingToken
    ) {

        assertThrows(
                IllegalStateException.class,
                () -> configuration.orderNotificationScheduler(
                        service,
                        customerToken,
                        messagingToken
                )
        );

        verifyNoInteractions(service);
    }

    @Test
    void shouldCreateSchedulerWithConfiguredCredentials() {

        OrderNotificationScheduler scheduler =
                configuration.orderNotificationScheduler(
                        service,
                        "customer-token",
                        "messaging-token"
                );

        assertNotNull(scheduler);

        verifyNoInteractions(service);
    }
}