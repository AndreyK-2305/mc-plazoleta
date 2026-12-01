package com.pragma.plazoleta.domain.exception;

public class TraceabilityIntegrationException
        extends DomainException {

    private final boolean retryable;

    public TraceabilityIntegrationException(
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