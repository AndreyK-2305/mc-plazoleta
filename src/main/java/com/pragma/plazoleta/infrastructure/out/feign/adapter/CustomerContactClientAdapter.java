package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.infrastructure.out.feign.client.ICustomerContactFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.CustomerContactResponseDto;

import feign.FeignException;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@RequiredArgsConstructor
public class CustomerContactClientAdapter
        implements ICustomerContactPort {

    private final ICustomerContactFeignClient client;

    private final String serviceToken;

    @Override
    public String getCustomerPhoneNumber(Long customerId) {

        if (serviceToken.isBlank()) {
            throw new NotificationIntegrationException(
                    "Customer contact credential is not configured",
                    false
            );
        }

        ResponseEntity<CustomerContactResponseDto> response;

        try {

            response = client.getCustomerContact(
                    customerId,
                    serviceToken
            );

        } catch (FeignException exception) {

            throw NotificationFeignErrors.translate(
                    "Users service",
                    exception
            );
        }

        if (response == null
                || response.getStatusCode() != HttpStatus.OK
                || response.getBody() == null) {

            throw new NotificationIntegrationException(
                    "Unexpected customer contact response",
                    false
            );
        }

        CustomerContactResponseDto contact =
                response.getBody();

        if (!customerId.equals(contact.customerId())
                || contact.phoneNumber() == null
                || contact.phoneNumber().isBlank()) {

            throw new NotificationIntegrationException(
                    "Invalid customer contact response",
                    false
            );
        }

        return contact.phoneNumber();
    }
}