package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceUnavailableException;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserRoleResponseDto;
import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceClientAdapterTest {

    private static final Long USER_ID = 42L;
    private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "http://localhost/users/42/role",
            Map.of(), null, null, null);

    @Mock
    private IUserFeignClient client;

    @InjectMocks
    private UserServiceClientAdapter adapter;

    @ParameterizedTest
    @ValueSource(strings = {"OWNER", "CUSTOMER"})
    void shouldReturnRoleForExistingUser(String role) {
        when(client.getUserRole(USER_ID)).thenReturn(new UserRoleResponseDto(role));

        assertEquals(Optional.of(role), adapter.findRoleByUserId(USER_ID));
    }

    @Test
    void shouldReturnEmptyOnlyForNotFound() {
        when(client.getUserRole(USER_ID)).thenThrow(httpError(404));

        assertEquals(Optional.empty(), adapter.findRoleByUserId(USER_ID));
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 400, 401, 403, 418, 500, 503})
    void shouldPropagateUnexpectedHttpStatusAsExternalResponseError(int status) {
        FeignException failure = httpError(status);
        when(client.getUserRole(USER_ID)).thenThrow(failure);

        UserServiceResponseException thrown = assertThrows(UserServiceResponseException.class,
                () -> adapter.findRoleByUserId(USER_ID));

        assertSame(failure, thrown.getCause());
    }

    @ParameterizedTest
    @MethodSource("transportFailures")
    void shouldTranslateTransportFailure(IOException cause) {
        RetryableException failure = new RetryableException(
                -1, cause.getMessage(), Request.HttpMethod.GET, cause, (Long) null, REQUEST);
        when(client.getUserRole(USER_ID)).thenThrow(failure);

        UserServiceUnavailableException thrown = assertThrows(UserServiceUnavailableException.class,
                () -> adapter.findRoleByUserId(USER_ID));

        assertSame(failure, thrown.getCause());
    }

    @Test
    void shouldTranslateTimeoutWhileReadingResponseBody() {
        DecodeException failure = new DecodeException(
                200, "Read failed", REQUEST, new IOException(new SocketTimeoutException("Read timed out")));
        when(client.getUserRole(USER_ID)).thenThrow(failure);

        UserServiceUnavailableException thrown = assertThrows(UserServiceUnavailableException.class,
                () -> adapter.findRoleByUserId(USER_ID));

        assertSame(failure, thrown.getCause());
    }

    @ParameterizedTest
    @MethodSource("emptyRoles")
    void shouldRejectEmptyRoleResponse(UserRoleResponseDto response) {
        when(client.getUserRole(USER_ID)).thenReturn(response);

        assertThrows(UserServiceResponseException.class, () -> adapter.findRoleByUserId(USER_ID));
    }

    static Stream<IOException> transportFailures() {
        return Stream.of(new ConnectException("Connection refused"), new SocketTimeoutException("Read timed out"));
    }

    static Stream<UserRoleResponseDto> emptyRoles() {
        return Stream.of(null, new UserRoleResponseDto(null), new UserRoleResponseDto(""), new UserRoleResponseDto(" "));
    }

    private FeignException httpError(int status) {
        Response response = Response.builder().request(REQUEST).status(status).reason("HTTP error").build();
        return FeignException.errorStatus("IUserFeignClient#getUserRole(Long)", response);
    }
}
