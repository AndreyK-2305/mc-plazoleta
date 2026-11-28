package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.spi.IUserServiceClientPort;
import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceUnavailableException;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserRoleResponseDto;
import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Optional;

@RequiredArgsConstructor
public class UserServiceClientAdapter implements IUserServiceClientPort {

    private final IUserFeignClient userFeignClient;

    @Override
    public Optional<String> findRoleByUserId(Long userId) {
        UserRoleResponseDto response;
        try {
            response = userFeignClient.getUserRole(userId);
        } catch (FeignException exception) {
            if (exception.status() == 404) {
                return Optional.empty();
            }
            if (isTransportFailure(exception)) {
                throw new UserServiceUnavailableException(exception);
            }
            throw new UserServiceResponseException(exception);
        }

        if (response == null || response.role() == null || response.role().isBlank()) {
            throw new UserServiceResponseException("Users service returned an empty role");
        }
        return Optional.of(response.role());
    }

    private boolean isTransportFailure(FeignException exception) {
        if (exception instanceof RetryableException && exception.status() == -1) {
            return true;
        }
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof ConnectException) {
                return true;
            }
        }
        return false;
    }
}
