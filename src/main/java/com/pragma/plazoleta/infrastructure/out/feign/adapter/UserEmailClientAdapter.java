package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.spi.IUserEmailPort;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserEmailFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserEmailResponseDto;

import feign.FeignException;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.function.Supplier;

@RequiredArgsConstructor
public class UserEmailClientAdapter implements IUserEmailPort {

    private final IUserEmailFeignClient client;

    private final String serviceToken;

    @Override
    public String getCustomerEmail(Long customerId) {

        return retrieveEmail(
                customerId,
                () -> client.getCustomerEmail(
                        customerId,
                        serviceToken
                )
        );
    }

    @Override
    public String getEmployeeEmail(Long employeeId) {

        return retrieveEmail(
                employeeId,
                () -> client.getEmployeeEmail(
                        employeeId,
                        serviceToken
                )
        );
    }

    private String retrieveEmail(
            Long userId,
            Supplier<ResponseEntity<UserEmailResponseDto>> request
    ) {

        if (serviceToken.isBlank()) {
            throw new TraceabilityIntegrationException(
                    "User email credential is not configured",
                    false
            );
        }

        ResponseEntity<UserEmailResponseDto> response;

        try {

            response = request.get();

        } catch (FeignException exception) {

            throw TraceabilityFeignErrors.translate(
                    "Users service",
                    exception
            );
        }

        if (response == null
                || response.getStatusCode() != HttpStatus.OK
                || response.getBody() == null) {

            throw new TraceabilityIntegrationException(
                    "Unexpected user email response",
                    false
            );
        }

        UserEmailResponseDto body = response.getBody();

        if (!userId.equals(body.userId())
                || body.email() == null
                || body.email().isBlank()) {

            throw new TraceabilityIntegrationException(
                    "Invalid user email response",
                    false
            );
        }

        return body.email();
    }
}