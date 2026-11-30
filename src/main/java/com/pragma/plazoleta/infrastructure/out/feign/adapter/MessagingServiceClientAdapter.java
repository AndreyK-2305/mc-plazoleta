package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.infrastructure.out.feign.client.IMessagingFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageRequestDto;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageResponseDto;

import feign.FeignException;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
public class MessagingServiceClientAdapter
        implements IMessagingServicePort {

    private static final Set<String> ACCEPTED_STATUSES =
            Set.of(
                    "accepted",
                    "queued",
                    "sending",
                    "sent",
                    "delivered"
            );

    private final IMessagingFeignClient client;

    private final String serviceToken;

    @Override
    public String sendOrderReady(
            UUID notificationId,
            Long orderId,
            String phoneNumber,
            String pin
    ) {

        if (serviceToken.isBlank()) {

            throw new NotificationIntegrationException(
                    "Messaging credential is not configured",
                    false
            );
        }

        OrderReadyMessageRequestDto request =
                new OrderReadyMessageRequestDto(
                        notificationId,
                        orderId,
                        phoneNumber,
                        pin
                );

        ResponseEntity<OrderReadyMessageResponseDto> response;

        try {

            response = client.sendOrderReady(
                    serviceToken,
                    request
            );

        } catch (FeignException exception) {

            throw NotificationFeignErrors.translate(
                    "Messaging service",
                    exception
            );
        }

        if (response == null
                || response.getStatusCode() != HttpStatus.OK
                || response.getBody() == null) {

            throw new NotificationIntegrationException(
                    "Unexpected messaging response",
                    false
            );
        }

        OrderReadyMessageResponseDto message =
                response.getBody();

        if (message.messageSid() == null
                || message.messageSid().isBlank()
                || message.messageSid().length() > 64
                || message.status() == null
                || !ACCEPTED_STATUSES.contains(message.status())) {

            throw new NotificationIntegrationException(
                    "Invalid messaging response",
                    false
            );
        }

        return message.messageSid();
    }
}