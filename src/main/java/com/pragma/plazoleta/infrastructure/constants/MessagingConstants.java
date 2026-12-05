package com.pragma.plazoleta.infrastructure.constants;

import java.util.Set;

public final class MessagingConstants {

    public static final Set<String> ACCEPTED_STATUSES = Set.of(
            "accepted",
            "queued",
            "sending",
            "sent",
            "delivered"
    );

    private MessagingConstants() {
    }
}
