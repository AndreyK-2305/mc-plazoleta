package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;

import feign.FeignException;

final class NotificationFeignErrors {

    private NotificationFeignErrors() {
    }

    static NotificationIntegrationException translate(
            String service,
            FeignException exception
    ) {

        int status = exception.status();

        boolean retryable = status == -1
                || status == 408
                || status == 429
                || (status >= 500 && status <= 599);

        return new NotificationIntegrationException(
                service + " request failed. HTTP status: " + status,
                retryable
        );
    }
}