package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;

import feign.FeignException;
import feign.codec.DecodeException;

final class TraceabilityFeignErrors {

    private TraceabilityFeignErrors() {
    }

    static TraceabilityIntegrationException translate(
            String service,
            FeignException exception
    ) {

        int status = exception.status();

        boolean retryable = !(exception instanceof DecodeException) && (status == -1
                || status == 408
                || status == 429
                || (status >= 500 && status <= 599));

        return new TraceabilityIntegrationException(
                service + " request failed. HTTP status: " + status,
                retryable
        );
    }
}