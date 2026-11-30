package com.pragma.plazoleta.domain.exception;

public class NotificationIntegrationException
        extends DomainException {

    private final boolean retryable;

    public NotificationIntegrationException(
            String message,
            boolean retryable
    ) {
        super(message);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}