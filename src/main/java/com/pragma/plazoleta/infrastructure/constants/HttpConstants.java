package com.pragma.plazoleta.infrastructure.constants;

public final class HttpConstants {

    public static final String MESSAGE_KEY = "message";
    public static final String UUID_PATTERN = "[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";
    public static final String SERVICE_TOKEN_HEADER = "X-Service-Token";
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private HttpConstants() {
    }
}
