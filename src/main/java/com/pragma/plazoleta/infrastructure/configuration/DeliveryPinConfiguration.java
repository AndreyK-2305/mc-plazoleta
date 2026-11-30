package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.infrastructure.out.security.DeliveryPinAdapter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DeliveryPinConfiguration {

    @Bean
    public IDeliveryPinPort deliveryPinPort(

            @Value("${orders.delivery-pin.hmac-key:}")
            String hmacKey,

            @Value("${orders.delivery-pin.encryption-key:}")
            String encryptionKey
    ) {

        return new DeliveryPinAdapter(
                hmacKey,
                encryptionKey
        );
    }
}