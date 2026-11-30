package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.infrastructure.out.feign.client.ICustomerContactFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.dto.CustomerContactResponseDto;

import feign.FeignException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerContactClientAdapterTest {

    private static final Long CUSTOMER_ID = 1L;

    private static final String SERVICE_TOKEN =
            "test-customer-contact-token";

    @Mock
    private ICustomerContactFeignClient client;

    private CustomerContactClientAdapter adapter;

    @BeforeEach
    void setUp() {

        adapter = new CustomerContactClientAdapter(
                client,
                SERVICE_TOKEN
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "3001234567",
            "+573001234567",
            "573001234567"
    })
    void shouldReturnOriginalPhoneNumberWithoutNormalization(
            String phoneNumber
    ) {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(
                ResponseEntity.ok(
                        new CustomerContactResponseDto(
                                CUSTOMER_ID,
                                phoneNumber
                        )
                )
        );

        String result = adapter.getCustomerPhoneNumber(
                CUSTOMER_ID
        );

        assertEquals(phoneNumber, result);

        verify(client).getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        );

        verifyNoMoreInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectMissingServiceCredential(String token) {

        CustomerContactClientAdapter invalidAdapter =
                new CustomerContactClientAdapter(
                        client,
                        token
                );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> invalidAdapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());

        verifyNoInteractions(client);
    }

    @Test
    void shouldRejectNullResponse() {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(null);

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());
    }

    @Test
    void shouldRejectEmptyResponseBody() {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(
                ResponseEntity.ok().build()
        );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());
    }

    @ParameterizedTest
    @ValueSource(ints = {201, 202, 206})
    void shouldRejectUnexpectedSuccessfulHttpStatus(
            int status
    ) {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(
                ResponseEntity.status(status)
                        .body(
                                new CustomerContactResponseDto(
                                        CUSTOMER_ID,
                                        "3001234567"
                                )
                        )
        );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());
    }

    @Test
    void shouldRejectNoContentResponse() {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(
                ResponseEntity.status(HttpStatus.NO_CONTENT)
                        .build()
        );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());
    }

    @ParameterizedTest
    @MethodSource("invalidContactResponses")
    void shouldRejectInvalidCustomerContactResponse(
            CustomerContactResponseDto response
    ) {

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenReturn(
                ResponseEntity.ok(response)
        );

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertFalse(exception.isRetryable());
    }

    private static Stream<CustomerContactResponseDto>
    invalidContactResponses() {

        return Stream.of(

                new CustomerContactResponseDto(
                        99L,
                        "3001234567"
                ),

                new CustomerContactResponseDto(
                        null,
                        "3001234567"
                ),

                new CustomerContactResponseDto(
                        CUSTOMER_ID,
                        null
                ),

                new CustomerContactResponseDto(
                        CUSTOMER_ID,
                        ""
                ),

                new CustomerContactResponseDto(
                        CUSTOMER_ID,
                        " "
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

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenThrow(remoteFailure);

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertEquals(
                retryable,
                exception.isRetryable()
        );

        assertTrue(
                exception.getMessage()
                        .contains(String.valueOf(status))
        );

        assertNull(exception.getCause());

        verify(client, times(1))
                .getCustomerContact(
                        CUSTOMER_ID,
                        SERVICE_TOKEN
                );
    }

    @Test
    void shouldNotExposeRemoteExceptionDetails() {

        FeignException remoteFailure =
                mock(FeignException.class);

        when(remoteFailure.status())
                .thenReturn(500);

        when(client.getCustomerContact(
                CUSTOMER_ID,
                SERVICE_TOKEN
        )).thenThrow(remoteFailure);

        NotificationIntegrationException exception =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> adapter.getCustomerPhoneNumber(
                                CUSTOMER_ID
                        )
                );

        assertEquals(
                "Users service request failed. HTTP status: 500",
                exception.getMessage()
        );

        assertNull(exception.getCause());

        verify(remoteFailure, never()).getMessage();
        verify(remoteFailure, never()).contentUTF8();
    }
}