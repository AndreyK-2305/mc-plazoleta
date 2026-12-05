package com.pragma.plazoleta.infrastructure.constants;

public final class InfrastructureProperties {

    public static final String SERVICES_TRACEABILITY_INTERNAL_TOKEN_OPTIONAL =
            "${services.traceability.internal-token:}";
    public static final String ORDERS_TRACEABILITY_LEASE_MS = "${orders.traceability.lease-ms}";
    public static final String ORDERS_TRACEABILITY_MAX_ATTEMPTS = "${orders.traceability.max-attempts}";
    public static final String SERVICES_USERS_USER_EMAIL_TOKEN = "${services.users.user-email-token}";
    public static final String SERVICES_TRACEABILITY_INTERNAL_TOKEN = "${services.traceability.internal-token}";
    public static final String SERVICES_USERS_CUSTOMER_CONTACT_TOKEN_OPTIONAL =
            "${services.users.customer-contact-token:}";
    public static final String SERVICES_MESSAGING_INTERNAL_TOKEN_OPTIONAL =
            "${services.messaging.internal-token:}";
    public static final String SECURITY_JWT_PUBLIC_KEY = "${security.jwt.public-key}";
    public static final String ORDERS_DELIVERY_PIN_HMAC_KEY_OPTIONAL = "${orders.delivery-pin.hmac-key:}";
    public static final String ORDERS_DELIVERY_PIN_ENCRYPTION_KEY_OPTIONAL =
            "${orders.delivery-pin.encryption-key:}";
    public static final String SERVICES_USERS_CUSTOMER_CONTACT_TOKEN = "${services.users.customer-contact-token}";
    public static final String SERVICES_MESSAGING_INTERNAL_TOKEN = "${services.messaging.internal-token}";
    public static final String SERVICES_USERS_USER_EMAIL_TOKEN_OPTIONAL = "${services.users.user-email-token:}";
    public static final String APP_DESCRIPTION = "${appDescription}";
    public static final String APP_VERSION = "${appVersion}";
    public static final String SERVICES_USERS_INTERNAL_TOKEN = "${services.users.internal-token}";

    public static final String USERS_URL = "${services.users.url}";
    public static final String MESSAGING_URL = "${services.messaging.url}";
    public static final String TRACEABILITY_URL = "${services.traceability.url}";
    public static final String TRACEABILITY_POLL_DELAY = "${orders.traceability.poll-delay-ms}";
    public static final String NOTIFICATION_POLL_DELAY = "${orders.notifications.poll-delay-ms:2000}";

    private InfrastructureProperties() {
    }
}
