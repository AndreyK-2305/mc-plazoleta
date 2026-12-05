package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.infrastructure.out.security.DeliveryPinAdapter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DeliveryPinConfiguration {

    @Bean
    public IDeliveryPinPort deliveryPinPort(

            @Value(InfrastructureProperties.ORDERS_DELIVERY_PIN_HMAC_KEY_OPTIONAL)
            String hmacKey,

            @Value(InfrastructureProperties.ORDERS_DELIVERY_PIN_ENCRYPTION_KEY_OPTIONAL)
            String encryptionKey
    ) {

        return new DeliveryPinAdapter(
                hmacKey,
                encryptionKey
        );
    }
}