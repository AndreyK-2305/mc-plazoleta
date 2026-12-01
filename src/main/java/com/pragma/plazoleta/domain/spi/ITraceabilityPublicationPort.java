package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import java.time.Duration;
import java.util.Optional;

public interface ITraceabilityPublicationPort {

    record Claim(TraceabilityEvent event, String token, int attempt) {}

    Optional<Claim> claim(Duration lease, int maxAttempts);
    boolean saveEmails(Claim claim, String customerEmail, String employeeEmail);
    void complete(Claim claim);
    void fail(Claim claim, String reason, Duration delay);
}
