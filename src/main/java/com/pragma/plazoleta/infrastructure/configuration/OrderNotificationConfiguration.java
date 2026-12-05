package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;
import com.pragma.plazoleta.domain.usecase.OrderNotificationUseCase;
import com.pragma.plazoleta.infrastructure.input.scheduler.OrderNotificationScheduler;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.OrderNotificationJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderNotificationRepository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.beans.factory.annotation.Value;

import java.time.Clock;

@Configuration
@EnableScheduling
public class OrderNotificationConfiguration {

    @Bean
    public IOrderNotificationPersistencePort orderNotificationPersistencePort(
            IOrderNotificationRepository repository
    ) {

        return new OrderNotificationJpaAdapter(repository);
    }

    @Bean
    public IOrderNotificationServicePort orderNotificationServicePort(
            IOrderNotificationPersistencePort persistencePort,
            IDeliveryPinPort deliveryPinPort,
            ICustomerContactPort customerContactPort,
            IMessagingServicePort messagingServicePort,
            Clock orderClock
    ) {

        return new OrderNotificationUseCase(
                persistencePort,
                deliveryPinPort,
                customerContactPort,
                messagingServicePort,
                orderClock
        );
    }

    @Bean
    @ConditionalOnProperty(
            name = "orders.notifications.enabled",
            havingValue = "true"
    )
    public OrderNotificationScheduler orderNotificationScheduler(
            IOrderNotificationServicePort notificationServicePort,

            @Value(InfrastructureProperties.SERVICES_USERS_CUSTOMER_CONTACT_TOKEN_OPTIONAL)
            String customerContactToken,

            @Value(InfrastructureProperties.SERVICES_MESSAGING_INTERNAL_TOKEN_OPTIONAL)
            String messagingServiceToken
    ) {

        if (customerContactToken.isBlank()) {
            throw new IllegalStateException(
                    "Customer contact credential must be configured "
                            + "when notifications are enabled"
            );
        }

        if (messagingServiceToken.isBlank()) {
            throw new IllegalStateException(
                    "Messaging credential must be configured "
                            + "when notifications are enabled"
            );
        }

        return new OrderNotificationScheduler(
                notificationServicePort
        );
    }
}