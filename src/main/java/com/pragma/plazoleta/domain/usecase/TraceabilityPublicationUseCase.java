package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort.Claim;
import com.pragma.plazoleta.domain.spi.ITraceabilityServicePort;
import com.pragma.plazoleta.domain.spi.IUserEmailPort;

import java.time.Duration;

public class TraceabilityPublicationUseCase {

    private final ITraceabilityPublicationPort outbox;
    private final IUserEmailPort users;
    private final ITraceabilityServicePort traceability;
    private final Duration lease;
    private final int maxAttempts;

    public TraceabilityPublicationUseCase(ITraceabilityPublicationPort outbox, IUserEmailPort users,
                                          ITraceabilityServicePort traceability, Duration lease, int maxAttempts) {
        if (lease.isZero() || lease.isNegative() || maxAttempts < 1) {
            throw new IllegalArgumentException(DomainErrorMessages.INVALID_TRACEABILITY_PUBLICATION_SETTINGS);
        }
        this.outbox = outbox;
        this.users = users;
        this.traceability = traceability;
        this.lease = lease;
        this.maxAttempts = maxAttempts;
    }

    public void publishNext() {
        outbox.claim(lease, maxAttempts).ifPresent(this::publish);
    }

    private void publish(Claim claim) {
        TraceabilityEvent event = claim.event();
        String customerEmail = event.customerEmail();
        String employeeEmail = event.employeeEmail();
        try {
            if (customerEmail == null) {
                customerEmail = users.getCustomerEmail(event.customerId());
                if (!outbox.saveEmails(claim, customerEmail, employeeEmail)) {
                    return;
                }
            }
            if (event.employeeId() != null && employeeEmail == null) {
                employeeEmail = users.getEmployeeEmail(event.employeeId());
            }
            if (!outbox.saveEmails(claim, customerEmail, employeeEmail)) {
                return;
            }
            traceability.publishEvent(new TraceabilityEvent(event.eventId(), event.orderId(),
                    event.customerId(), customerEmail, event.restaurantId(), event.occurredAt(),
                    event.previousStatus(), event.newStatus(), event.employeeId(), employeeEmail));
            outbox.complete(claim);
        } catch (TraceabilityIntegrationException exception) {
            Duration delay = exception.isRetryable() && claim.attempt() < maxAttempts
                    ? Duration.ofSeconds(5L << Math.min(claim.attempt() - 1, 6)) : null;
            outbox.fail(claim, exception.getMessage(), delay);
        }
    }
}
