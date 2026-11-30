package com.pragma.plazoleta.infrastructure.out.feign.dto;

import java.util.UUID;

public record OrderReadyMessageRequestDto(

        UUID notificationId,

        Long orderId,

        String phoneNumber,

        String pin

) {

    @Override
    public String toString() {

        return "OrderReadyMessageRequestDto[notificationId="
                + notificationId
                + ", orderId="
                + orderId
                + ", phoneNumber=REDACTED, pin=REDACTED]";
    }
}