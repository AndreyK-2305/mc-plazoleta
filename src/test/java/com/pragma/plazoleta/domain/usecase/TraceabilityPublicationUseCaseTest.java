package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort.Claim;
import com.pragma.plazoleta.domain.spi.ITraceabilityServicePort;
import com.pragma.plazoleta.domain.spi.IUserEmailPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.mockito.Mockito.*;

class TraceabilityPublicationUseCaseTest {

    private static final Duration LEASE = Duration.ofMinutes(1);
    private static final String CUSTOMER = "customer@example.com";
    private static final String EMPLOYEE = "employee@example.com";
    private final ITraceabilityPublicationPort outbox = mock(ITraceabilityPublicationPort.class);
    private final IUserEmailPort users = mock(IUserEmailPort.class);
    private final ITraceabilityServicePort receiver = mock(ITraceabilityServicePort.class);
    private final TraceabilityPublicationUseCase useCase =
            new TraceabilityPublicationUseCase(outbox, users, receiver, LEASE, 2);

    @Test
    void retriesTheSameEnrichedEventAfterLosingTheResponse() {
        TraceabilityEvent original = event(null, null, 4L);
        TraceabilityEvent enriched = event(CUSTOMER, EMPLOYEE, 4L);
        Claim first = new Claim(original, "first", 1);
        Claim second = new Claim(enriched, "second", 2);
        when(outbox.claim(LEASE, 2)).thenReturn(Optional.of(first), Optional.of(second));
        when(outbox.saveEmails(first, CUSTOMER, null)).thenReturn(true);
        when(outbox.saveEmails(first, CUSTOMER, EMPLOYEE)).thenReturn(true);
        when(outbox.saveEmails(second, CUSTOMER, EMPLOYEE)).thenReturn(true);
        when(users.getCustomerEmail(2L)).thenReturn(CUSTOMER);
        when(users.getEmployeeEmail(4L)).thenReturn(EMPLOYEE);
        doThrow(new TraceabilityIntegrationException("Timeout", true))
                .doNothing().when(receiver).publishEvent(enriched);

        useCase.publishNext();
        useCase.publishNext();

        var ordered = inOrder(outbox, receiver);
        ordered.verify(outbox).saveEmails(first, CUSTOMER, EMPLOYEE);
        ordered.verify(receiver).publishEvent(enriched);
        ordered.verify(outbox).fail(first, "Timeout", Duration.ofSeconds(5));
        ordered.verify(outbox).saveEmails(second, CUSTOMER, EMPLOYEE);
        ordered.verify(receiver).publishEvent(enriched);
        ordered.verify(outbox).complete(second);
        verify(outbox, never()).complete(first);
        verify(users).getCustomerEmail(2L);
        verify(users).getEmployeeEmail(4L);
    }

    @Test
    void pendingOrderOnlyLooksUpCustomer() {
        Claim claim = new Claim(event(null, null, null), "claim", 1);
        when(outbox.claim(LEASE, 2)).thenReturn(Optional.of(claim));
        when(users.getCustomerEmail(2L)).thenReturn(CUSTOMER);
        when(outbox.saveEmails(claim, CUSTOMER, null)).thenReturn(true);

        useCase.publishNext();

        verify(users).getCustomerEmail(2L);
        verifyNoMoreInteractions(users);
        verify(receiver).publishEvent(event(CUSTOMER, null, null));
        verify(outbox).complete(claim);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void retainsPermanentAndExhaustedFailures(boolean retryable) {
        Claim claim = new Claim(event(null, null, null), "claim", retryable ? 2 : 1);
        when(outbox.claim(LEASE, 2)).thenReturn(Optional.of(claim));
        when(users.getCustomerEmail(2L)).thenThrow(new TraceabilityIntegrationException("Users failure", retryable));

        useCase.publishNext();

        verify(outbox).fail(claim, "Users failure", null);
        verifyNoInteractions(receiver);
    }

    private TraceabilityEvent event(String customer, String employee, Long employeeId) {
        return new TraceabilityEvent("37cab12a-eb85-43f7-95f4-3d59efdeff21", 1L, 2L, customer, 3L,
                Instant.parse("2026-11-29T12:30:45.123456789Z"),
                employeeId == null ? null : OrderStatus.PENDING,
                employeeId == null ? OrderStatus.PENDING : OrderStatus.IN_PREPARATION, employeeId, employee);
    }
}
