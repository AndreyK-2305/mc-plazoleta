package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import com.pragma.plazoleta.infrastructure.out.feign.client.ITraceabilityFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserEmailFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.TraceabilityEventRequestDto;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserEmailResponseDto;
import feign.FeignException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.ResponseEntity;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TraceabilityClientsTest {

    private final IUserEmailFeignClient users = mock(IUserEmailFeignClient.class);
    private final ITraceabilityFeignClient receiver = mock(ITraceabilityFeignClient.class);
    private final UserEmailClientAdapter emails = new UserEmailClientAdapter(users, "users-test");
    private final TraceabilityServiceClientAdapter publication =
            new TraceabilityServiceClientAdapter(receiver, "trace-test");
    private final TraceabilityEvent event = new TraceabilityEvent("37cab12a-eb85-43f7-95f4-3d59efdeff21",
            1L, 2L, "customer@example.com", 3L, Instant.EPOCH, null, OrderStatus.PENDING, null, null);

    @Test
    void sendsSeparateCredentialsAndMapsTheReceiverContract() {
        when(users.getCustomerEmail(2L, "users-test"))
                .thenReturn(ResponseEntity.ok(new UserEmailResponseDto(2L, "customer@example.com")));
        when(users.getEmployeeEmail(4L, "users-test"))
                .thenReturn(ResponseEntity.ok(new UserEmailResponseDto(4L, "employee@example.com")));
        var dto = new TraceabilityEventRequestDto(event.eventId(), 1L, 2L, event.customerEmail(),
                3L, Instant.EPOCH, null, "PENDING", null, null);
        when(receiver.publishEvent("trace-test", dto)).thenReturn(ResponseEntity.noContent().build());

        assertEquals(event.customerEmail(), emails.getCustomerEmail(2L));
        assertEquals("employee@example.com", emails.getEmployeeEmail(4L));
        publication.publishEvent(event);
        verify(receiver).publishEvent("trace-test", dto);
    }

    @Test
    void refusesMissingTokensBeforeMakingHttpCalls() {
        assertFalse(assertThrows(TraceabilityIntegrationException.class,
                () -> new UserEmailClientAdapter(users, "").getCustomerEmail(2L)).isRetryable());
        assertFalse(assertThrows(TraceabilityIntegrationException.class,
                () -> new TraceabilityServiceClientAdapter(receiver, "").publishEvent(event)).isRetryable());
        verifyNoInteractions(users, receiver);
    }

    @Test
    void rejectsInvalidResponses() {
        when(users.getCustomerEmail(2L, "users-test")).thenReturn(
                ResponseEntity.ok(new UserEmailResponseDto(9L, "other@example.com")),
                ResponseEntity.ok(new UserEmailResponseDto(2L, " ")));
        when(receiver.publishEvent(eq("trace-test"), any())).thenReturn(ResponseEntity.ok().build());

        assertFalse(assertThrows(TraceabilityIntegrationException.class,
                () -> emails.getCustomerEmail(2L)).isRetryable());
        assertFalse(assertThrows(TraceabilityIntegrationException.class,
                () -> emails.getCustomerEmail(2L)).isRetryable());
        assertFalse(assertThrows(TraceabilityIntegrationException.class,
                () -> publication.publishEvent(event)).isRetryable());
        assertFalse(TraceabilityFeignErrors.translate("Users", mock(DecodeException.class)).isRetryable());
    }

    @ParameterizedTest
    @CsvSource({"-1,true", "408,true", "429,true", "500,true", "503,true",
                "400,false", "401,false", "403,false", "404,false", "409,false"})
    void classifiesHttpFailuresWithoutLeakingResponseDetails(int status, boolean retryable) {
        FeignException failure = mock(FeignException.class);
        when(failure.status()).thenReturn(status);
        when(users.getCustomerEmail(2L, "users-test")).thenThrow(failure);
        when(receiver.publishEvent(eq("trace-test"), any())).thenThrow(failure);

        for (var translated : new TraceabilityIntegrationException[]{
                assertThrows(TraceabilityIntegrationException.class, () -> emails.getCustomerEmail(2L)),
                assertThrows(TraceabilityIntegrationException.class, () -> publication.publishEvent(event))}) {
            assertEquals(retryable, translated.isRetryable());
            assertNull(translated.getCause());
        }
    }
}
