package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.infrastructure.out.feign.client.IMessagingFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageRequestDto;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageResponseDto;

import feign.FeignException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.ResponseEntity;

import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessagingServiceClientAdapterTest {

    private static final UUID NOTIFICATION_ID =
            UUID.fromString(
                    "6e2146dd-63d4-4490-88e5-8cb8d37b4ae1"
            );

    private static final Long ORDER_ID = 12L;

    private static final String PHONE_NUMBER =
            "3001234567";

    private static final String PIN =
            "038192";

    private static final String SERVICE_TOKEN =
            "test-messaging-service-token";

    private static final String MESSAGE_SID =
            "SM0123456789abcdef0123456789abcdef";

    @Mock
    private IMessagingFeignClient client;

    @Captor
    private ArgumentCaptor<OrderReadyMessageRequestDto>
            requestCaptor;

    private MessagingServiceClientAdapter adapter;

    @BeforeEach
    void setUp() {

        adapter = new MessagingServiceClientAdapter(
                client,
                SERVICE_TOKEN
        );
    }

    @Test
    void shouldSendCompleteNotificationAndReturnProviderMessageId() {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(
                ResponseEntity.ok(
                        new OrderReadyMessageResponseDto(
                                MESSAGE_SID,
                                "queued"
                        )
                )
        );

        String result = sendNotification();

        assertEquals(MESSAGE_SID, result);

        verify(client).sendOrderReady(
                eq(SERVICE_TOKEN),
                requestCaptor.capture()
        );

        OrderReadyMessageRequestDto request =
                requestCaptor.getValue();

        assertEquals(
                NOTIFICATION_ID,
                request.notificationId()
        );

        assertEquals(ORDER_ID, request.orderId());

        assertEquals(
                PHONE_NUMBER,
                request.phoneNumber()
        );

        assertEquals(PIN, request.pin());

        verifyNoMoreInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "accepted",
            "queued",
            "sending",
            "sent",
            "delivered"
    })
    void shouldAcceptValidProviderStatuses(String status) {

        givenResponse(
                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        status
                )
        );

        assertEquals(
                MESSAGE_SID,
                sendNotification()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectMissingServiceCredential(
            String serviceToken
    ) {

        MessagingServiceClientAdapter invalidAdapter =
                new MessagingServiceClientAdapter(
                        client,
                        serviceToken
                );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> invalidAdapter.sendOrderReady(
                                NOTIFICATION_ID,
                                ORDER_ID,
                                PHONE_NUMBER,
                                PIN
                        )
                );

        assertFalse(exception.isRetryable());

        verifyNoInteractions(client);
    }

    @Test
    void shouldRejectNullResponse() {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(null);

        assertPermanentFailure();
    }

    @Test
    void shouldRejectEmptyResponseBody() {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(
                ResponseEntity.ok().build()
        );

        assertPermanentFailure();
    }

    @ParameterizedTest
    @ValueSource(ints = {201, 202, 206})
    void shouldRejectUnexpectedSuccessfulHttpStatus(
            int status
    ) {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(
                ResponseEntity.status(status)
                        .body(
                                new OrderReadyMessageResponseDto(
                                        MESSAGE_SID,
                                        "queued"
                                )
                        )
        );

        assertPermanentFailure();
    }

    @Test
    void shouldRejectNoContentResponse() {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(
                ResponseEntity.noContent().build()
        );

        assertPermanentFailure();
    }

    @ParameterizedTest
    @MethodSource("invalidMessagingResponses")
    void shouldRejectInvalidMessagingResponse(
            OrderReadyMessageResponseDto response
    ) {

        givenResponse(response);

        assertPermanentFailure();
    }

    private static Stream<OrderReadyMessageResponseDto>
    invalidMessagingResponses() {

        return Stream.of(

                new OrderReadyMessageResponseDto(
                        null,
                        "queued"
                ),

                new OrderReadyMessageResponseDto(
                        "",
                        "queued"
                ),

                new OrderReadyMessageResponseDto(
                        " ",
                        "queued"
                ),

                new OrderReadyMessageResponseDto(
                        "S".repeat(65),
                        "queued"
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        null
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        ""
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        "failed"
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        "undelivered"
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        "canceled"
                ),

                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        "unexpected"
                )
        );
    }

    @ParameterizedTest
    @CsvSource({
            "-1, true",
            "400, false",
            "401, false",
            "403, false",
            "404, false",
            "408, true",
            "409, false",
            "422, false",
            "429, true",
            "500, true",
            "502, true",
            "503, true",
            "504, true",
            "599, true"
    })
    void shouldClassifyRemoteFailures(
            int status,
            boolean retryable
    ) {

        FeignException remoteFailure =
                mock(FeignException.class);

        when(remoteFailure.status())
                .thenReturn(status);

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenThrow(remoteFailure);

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertEquals(
                retryable,
                exception.isRetryable()
        );

        assertEquals(
                "Messaging service request failed. HTTP status: "
                        + status,
                exception.getMessage()
        );

        assertNull(exception.getCause());

        verify(client, times(1))
                .sendOrderReady(
                        eq(SERVICE_TOKEN),
                        any(OrderReadyMessageRequestDto.class)
                );
    }

    @Test
    void shouldNotExposeRemoteExceptionDetails() {

        FeignException remoteFailure =
                mock(FeignException.class);

        when(remoteFailure.status())
                .thenReturn(500);

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenThrow(remoteFailure);

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertEquals(
                "Messaging service request failed. HTTP status: 500",
                exception.getMessage()
        );

        assertNull(exception.getCause());

        assertFalse(
                exception.getMessage().contains(PIN)
        );

        assertFalse(
                exception.getMessage().contains(PHONE_NUMBER)
        );

        assertFalse(
                exception.getMessage().contains(SERVICE_TOKEN)
        );

        verify(remoteFailure, never()).getMessage();
        verify(remoteFailure, never()).contentUTF8();
    }

    @Test
    void shouldRedactSensitiveRequestFieldsFromToString() {

        OrderReadyMessageRequestDto request =
                new OrderReadyMessageRequestDto(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        PHONE_NUMBER,
                        PIN
                );

        String representation = request.toString();

        assertFalse(representation.contains(PIN));

        assertFalse(
                representation.contains(PHONE_NUMBER)
        );

        assertTrue(
                representation.contains(
                        NOTIFICATION_ID.toString()
                )
        );

        assertTrue(
                representation.contains("pin=REDACTED")
        );

        assertTrue(
                representation.contains("phoneNumber=REDACTED")
        );
    }

    @Test
    void shouldPreserveNotificationIdAndPinAcrossInvocations() {

        givenResponse(
                new OrderReadyMessageResponseDto(
                        MESSAGE_SID,
                        "queued"
                )
        );

        sendNotification();
        sendNotification();

        verify(client, times(2))
                .sendOrderReady(
                        eq(SERVICE_TOKEN),
                        requestCaptor.capture()
                );

        var requests = requestCaptor.getAllValues();

        assertEquals(
                requests.get(0),
                requests.get(1)
        );

        assertEquals(
                NOTIFICATION_ID,
                requests.get(1).notificationId()
        );

        assertEquals(
                PIN,
                requests.get(1).pin()
        );
    }

    private String sendNotification() {

        return adapter.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        );
    }

    private void givenResponse(
            OrderReadyMessageResponseDto response
    ) {

        when(client.sendOrderReady(
                eq(SERVICE_TOKEN),
                any(OrderReadyMessageRequestDto.class)
        )).thenReturn(
                ResponseEntity.ok(response)
        );
    }

    private void assertPermanentFailure() {

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertFalse(exception.isRetryable());
    }
}