package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class TraceabilityOutboxAdapter implements ITraceabilityOutboxPort, ITraceabilityPublicationPort {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public TraceabilityOutboxAdapter(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(TraceabilityEvent event) {
        jdbc.update("""
                INSERT INTO order_traceability_outbox
                    (event_id, order_id, customer_id, restaurant_id, employee_id,
                     occurred_at, previous_status, new_status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, event.eventId(), event.orderId(), event.customerId(), event.restaurantId(),
                event.employeeId(), event.occurredAt().toString(),
                event.previousStatus() == null ? null : event.previousStatus().name(), event.newStatus().name());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Claim> claim(Duration lease, int maxAttempts) {
        long now = clock.millis();
        String token = UUID.randomUUID().toString();

        // Take expired leases before new work so interrupted publications are recovered.
        Optional<Claim> expired = jdbc.query("""
                SELECT * FROM order_traceability_outbox
                WHERE status = 'PROCESSING' AND lease_until <= ?
                ORDER BY lease_until, event_id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, index) -> toClaim(row, token), now).stream().findFirst();

        if (expired.isPresent() && expired.get().attempt() > maxAttempts) {
            jdbc.update("""
                    UPDATE order_traceability_outbox
                    SET status = 'FAILED', claim_token = NULL, lease_until = NULL,
                        last_error = 'Processing lease expired after final attempt'
                    WHERE event_id = ?
                    """, expired.get().event().eventId());
            return Optional.empty();
        }

        Optional<Claim> selected = expired.or(() -> jdbc.query("""
                SELECT * FROM order_traceability_outbox
                WHERE status = 'PENDING' AND next_attempt_at <= ?
                ORDER BY next_attempt_at, event_id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, index) -> toClaim(row, token), now).stream().findFirst());

        selected.ifPresent(claim -> jdbc.update("""
                UPDATE order_traceability_outbox
                SET status = 'PROCESSING', attempts = ?, claim_token = ?, lease_until = ?
                WHERE event_id = ?
                """, claim.attempt(), token, now + lease.toMillis(), claim.event().eventId()));
        return selected;
    }

    @Override
    public boolean saveEmails(Claim claim, String customerEmail, String employeeEmail) {
        return jdbc.update("""
                UPDATE order_traceability_outbox
                SET customer_email = COALESCE(customer_email, ?),
                    employee_email = COALESCE(employee_email, ?)
                WHERE event_id = ? AND claim_token = ? AND status = 'PROCESSING' AND lease_until > ?
                """, customerEmail, employeeEmail, claim.event().eventId(), claim.token(), clock.millis()) == 1;
    }

    @Override
    public void complete(Claim claim) {
        jdbc.update("""
                UPDATE order_traceability_outbox
                SET status = 'PROCESSED', processed_at = ?, last_error = NULL,
                    claim_token = NULL, lease_until = NULL
                WHERE event_id = ? AND claim_token = ? AND status = 'PROCESSING'
                """, clock.millis(), claim.event().eventId(), claim.token());
    }

    @Override
    public void fail(Claim claim, String reason, Duration delay) {
        jdbc.update("""
                UPDATE order_traceability_outbox
                SET status = ?, next_attempt_at = ?, last_error = ?, claim_token = NULL, lease_until = NULL
                WHERE event_id = ? AND claim_token = ? AND status = 'PROCESSING'
                """, delay == null ? "FAILED" : "PENDING",
                delay == null ? 0 : clock.millis() + delay.toMillis(),
                reason, claim.event().eventId(), claim.token());
    }

    private static Claim toClaim(java.sql.ResultSet row, String token) throws java.sql.SQLException {
        String previous = row.getString("previous_status");
        TraceabilityEvent event = new TraceabilityEvent(
                row.getString("event_id"), row.getLong("order_id"), row.getLong("customer_id"),
                row.getString("customer_email"), row.getLong("restaurant_id"),
                Instant.parse(row.getString("occurred_at")),
                previous == null ? null : OrderStatus.valueOf(previous),
                OrderStatus.valueOf(row.getString("new_status")), row.getObject("employee_id", Long.class),
                row.getString("employee_email"));
        return new Claim(event, token, row.getInt("attempts") + 1);
    }
}
