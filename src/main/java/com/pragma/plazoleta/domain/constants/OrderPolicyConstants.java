package com.pragma.plazoleta.domain.constants;

import java.time.Duration;

public final class OrderPolicyConstants {

    public static final int MAX_PIN_ATTEMPTS = 5;
    public static final Duration PIN_LOCK_DURATION = Duration.ofMinutes(5);

    private OrderPolicyConstants() {
    }
}
