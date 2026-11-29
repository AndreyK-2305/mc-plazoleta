package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.pragma.plazoleta.domain.exception.EmployeeProvisioningConflictException;
import com.pragma.plazoleta.domain.exception.InvalidEmployeeRequestException;
import com.pragma.plazoleta.domain.model.EmployeeRegistration;
import com.pragma.plazoleta.domain.spi.IEmployeeProvisioningPort;
import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceUnavailableException;
import com.pragma.plazoleta.infrastructure.out.feign.client.IEmployeeFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.InternalEmployeeActivationRequest;
import com.pragma.plazoleta.infrastructure.out.feign.dto.InternalEmployeeRequest;
import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.UUID;

@RequiredArgsConstructor
public class EmployeeServiceClientAdapter implements IEmployeeProvisioningPort {

    private final IEmployeeFeignClient client;

    @Override
    public long createDisabledEmployee(long restaurantId, UUID operationId, EmployeeRegistration employee) {
        ResponseEntity<JsonNode> response;
        try {
            response = client.createDisabledEmployee(operationId, new InternalEmployeeRequest(restaurantId, employee));
        } catch (FeignException exception) {
            if (exception.status() == 400) {
                throw new InvalidEmployeeRequestException();
            }
            throw translate(exception);
        }
        if (response == null || (response.getStatusCode() != HttpStatus.OK
                && response.getStatusCode() != HttpStatus.CREATED) || response.getBody() == null) {
            throw new UserServiceResponseException("Unexpected employee creation response");
        }
        JsonNode employeeId = response.getBody().path("employeeId");
        if (!employeeId.isIntegralNumber() || !employeeId.canConvertToLong() || employeeId.longValue() <= 0) {
            throw new UserServiceResponseException("Unexpected employee ID");
        }
        return employeeId.longValue();
    }

    @Override
    public void activateEmployee(long restaurantId, long employeeId, UUID operationId) {
        ResponseEntity<Void> response;
        try {
            response = client.activateEmployee(employeeId, operationId, new InternalEmployeeActivationRequest(restaurantId));
        } catch (FeignException exception) {
            throw translate(exception);
        }
        if (response == null || response.getStatusCode() != HttpStatus.NO_CONTENT) {
            throw new UserServiceResponseException("Unexpected employee activation response");
        }
    }

    private RuntimeException translate(FeignException exception) {
        if (exception.status() == 409) {
            return new EmployeeProvisioningConflictException();
        }
        // Feign errors can include the remote body. Keep them out of the exception chain.
        if (exception instanceof RetryableException && exception.status() == -1) {
            return new UserServiceUnavailableException(null);
        }
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof ConnectException) {
                return new UserServiceUnavailableException(null);
            }
        }
        return new UserServiceResponseException("Unexpected employee service response");
    }
}
