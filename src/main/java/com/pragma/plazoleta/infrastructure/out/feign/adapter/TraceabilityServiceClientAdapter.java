package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.domain.spi.ITraceabilityServicePort;
import com.pragma.plazoleta.infrastructure.out.feign.client.ITraceabilityFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.TraceabilityEventRequestDto;

import feign.FeignException;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@RequiredArgsConstructor
public class TraceabilityServiceClientAdapter
        implements ITraceabilityServicePort {

    private final ITraceabilityFeignClient client;

    private final String serviceToken;

    @Override
    public void publishEvent(TraceabilityEvent event) {

        if (serviceToken.isBlank()) {
            throw new TraceabilityIntegrationException(
                    "Traceability credential is not configured",
                    false
            );
        }

        TraceabilityEventRequestDto request = toRequest(event);

        ResponseEntity<Void> response;

        try {

            response = client.publishEvent(
                    serviceToken,
                    request
            );

        } catch (FeignException exception) {

            throw TraceabilityFeignErrors.translate(
                    "Traceability service",
                    exception
            );
        }

        if (response == null
                || response.getStatusCode() != HttpStatus.NO_CONTENT) {

            throw new TraceabilityIntegrationException(
                    "Unexpected traceability response",
                    false
            );
        }
    }

    private TraceabilityEventRequestDto toRequest(
            TraceabilityEvent event
    ) {

        return new TraceabilityEventRequestDto(
                event.eventId(),
                event.orderId(),
                event.customerId(),
                event.customerEmail(),
                event.restaurantId(),
                event.occurredAt(),
                event.previousStatus() == null
                        ? null
                        : event.previousStatus().name(),
                event.newStatus().name(),
                event.employeeId(),
                event.employeeEmail()
        );
    }
}