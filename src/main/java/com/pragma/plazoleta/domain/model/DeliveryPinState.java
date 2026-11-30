package com.pragma.plazoleta.domain.model;

import java.time.Instant;

public record DeliveryPinState(
        String hash,
        int failedAttempts,
        Instant lockedUntil
) {

    @Override
    public String toString() {
        return "DeliveryPinState[REDACTED]";
    }
}