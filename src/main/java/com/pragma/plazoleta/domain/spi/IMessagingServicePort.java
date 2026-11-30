package com.pragma.plazoleta.domain.spi;

import java.util.UUID;

public interface IMessagingServicePort {

    String sendOrderReady(
            UUID notificationId,
            Long orderId,
            String phoneNumber,
            String pin
    );
}