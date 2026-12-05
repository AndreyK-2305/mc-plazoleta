package com.pragma.plazoleta.domain.constants;

import java.time.Duration;

public final class NotificationConstants {

    public static final int MAX_ATTEMPTS = 5;
    public static final Duration LEASE_DURATION = Duration.ofSeconds(90);
    public static final long INITIAL_RETRY_SECONDS = 30;

    private NotificationConstants() {
    }
}
