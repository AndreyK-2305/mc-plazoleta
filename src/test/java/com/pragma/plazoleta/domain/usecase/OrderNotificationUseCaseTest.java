package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.domain.model.ClaimedOrderNotification;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IOrderNotificationPersistencePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderNotificationUseCaseTest {

    private static final UUID NOTIFICATION_ID =
            UUID.fromString(
                    "6e2146dd-63d4-4490-88e5-8cb8d37b4ae1"
            );

    private static final UUID LEASE_TOKEN =
            UUID.fromString(
                    "d3ac92bd-78c1-4bc1-851d-962819dcd9e1"
            );

    private static final Long ORDER_ID = 12L;

    private static final Long CUSTOMER_ID = 4L;

    private static final String PIN = "038192";

    private static final String PHONE_NUMBER = "3001234567";

    private static final String MESSAGE_SID =
            "SM0123456789abcdef0123456789abcdef";

    private static final byte[] ENCRYPTED_PIN =
            new byte[34];

    private static final Instant NOW =
            Instant.parse("2026-11-29T15:00:00Z");

    private static final Instant LEASE_UNTIL =
            NOW.plusSeconds(90);

    private static final int MAX_ATTEMPTS = 5;

    @Mock
    private IOrderNotificationPersistencePort persistencePort;

    @Mock
    private IDeliveryPinPort deliveryPinPort;

    @Mock
    private ICustomerContactPort customerContactPort;

    @Mock
    private IMessagingServicePort messagingServicePort;

    private OrderNotificationUseCase useCase;

    @BeforeEach
    void setUp() {

        useCase = new OrderNotificationUseCase(
                persistencePort,
                deliveryPinPort,
                customerContactPort,
                messagingServicePort,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    // ==========================================
    // SUCCESSFUL PROCESSING
    // ==========================================

    @Test
    void shouldDoNothingWhenNoNotificationIsAvailable() {

        when(persistencePort.claimNext(
                NOW,
                LEASE_UNTIL,
                MAX_ATTEMPTS
        )).thenReturn(Optional.empty());

        useCase.processNext();

        verify(persistencePort).claimNext(
                NOW,
                LEASE_UNTIL,
                MAX_ATTEMPTS
        );

        verifyNoMoreInteractions(persistencePort);

        verifyNoInteractions(
                deliveryPinPort,
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldProcessNotificationInCorrectOrder() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenAcceptedMessage();

        useCase.processNext();

        InOrder calls = inOrder(
                persistencePort,
                deliveryPinPort,
                customerContactPort,
                messagingServicePort
        );

        calls.verify(persistencePort).claimNext(
                NOW,
                LEASE_UNTIL,
                MAX_ATTEMPTS
        );

        calls.verify(deliveryPinPort).decrypt(
                ORDER_ID,
                ENCRYPTED_PIN
        );

        calls.verify(customerContactPort)
                .getCustomerPhoneNumber(CUSTOMER_ID);

        calls.verify(messagingServicePort)
                .sendOrderReady(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        PHONE_NUMBER,
                        PIN
                );

        calls.verify(persistencePort).markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        );

        verifyNoMoreInteractions(
                persistencePort,
                deliveryPinPort,
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldNotGenerateAnotherPinWhenRetrying() {

        givenClaimedNotification(3);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenAcceptedMessage();

        useCase.processNext();

        verify(deliveryPinPort).decrypt(
                ORDER_ID,
                ENCRYPTED_PIN
        );

        verify(deliveryPinPort, never()).generate();

        verify(deliveryPinPort, never())
                .hash(anyLong(), anyString());

        verify(deliveryPinPort, never())
                .encrypt(anyLong(), anyString());

        verify(messagingServicePort).sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        );

        verify(persistencePort).markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        );
    }

    @Test
    void shouldAllowSuccessfulProcessingOnLastAttempt() {

        givenClaimedNotification(5);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenAcceptedMessage();

        useCase.processNext();

        verify(persistencePort).markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        );

        verify(persistencePort, never())
                .markFailed(any(), any(), any());
    }

    // ==========================================
    // DECRYPTION FAILURES
    // ==========================================

    @Test
    void shouldPermanentlyFailWhenEncryptedPinIsInvalid() {

        givenClaimedNotification(1);

        when(deliveryPinPort.decrypt(
                ORDER_ID,
                ENCRYPTED_PIN
        )).thenThrow(
                new IllegalArgumentException(
                        "Invalid encrypted PIN"
                )
        );

        useCase.processNext();

        verifyPermanentFailure();

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    @Test
    void shouldPermanentlyFailWhenPinCannotBeDecrypted() {

        givenClaimedNotification(1);

        when(deliveryPinPort.decrypt(
                ORDER_ID,
                ENCRYPTED_PIN
        )).thenThrow(
                new IllegalStateException(
                        "Decryption failed"
                )
        );

        useCase.processNext();

        verifyPermanentFailure();

        verifyNoInteractions(
                customerContactPort,
                messagingServicePort
        );
    }

    // ==========================================
    // CUSTOMER CONTACT FAILURES
    // ==========================================

    @Test
    void shouldScheduleRetryWhenUsersServiceIsUnavailable() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenThrow(
                        new NotificationIntegrationException(
                                "Users unavailable",
                                true
                        )
                );

        useCase.processNext();

        verifyRetryAfter(30);

        verifyNoInteractions(messagingServicePort);
    }

    @Test
    void shouldPermanentlyFailWhenCustomerContactDoesNotExist() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenThrow(
                        new NotificationIntegrationException(
                                "Customer not found",
                                false
                        )
                );

        useCase.processNext();

        verifyPermanentFailure();

        verifyNoInteractions(messagingServicePort);
    }

    @Test
    void shouldRetryUnexpectedCustomerContactFailure() {

        givenClaimedNotification(2);

        givenDecryptedPin();

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenThrow(
                        new IllegalStateException(
                                "Unexpected users failure"
                        )
                );

        useCase.processNext();

        verifyRetryAfter(60);

        verifyNoInteractions(messagingServicePort);
    }

    @Test
    void shouldStopRetryingCustomerContactAfterMaximumAttempts() {

        givenClaimedNotification(5);

        givenDecryptedPin();

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenThrow(
                        new NotificationIntegrationException(
                                "Users unavailable",
                                true
                        )
                );

        useCase.processNext();

        verifyPermanentFailure();

        verifyNoInteractions(messagingServicePort);
    }

    // ==========================================
    // MESSAGING FAILURES AND BACKOFF
    // ==========================================

    @ParameterizedTest
    @CsvSource({
            "1, 30",
            "2, 60",
            "3, 120",
            "4, 240"
    })
    void shouldApplyExponentialBackoff(
            int attempts,
            long expectedDelaySeconds
    ) {

        givenClaimedNotification(attempts);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenMessagingFailure(true);

        useCase.processNext();

        verifyRetryAfter(expectedDelaySeconds);

        verify(messagingServicePort, times(1))
                .sendOrderReady(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        PHONE_NUMBER,
                        PIN
                );
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    void shouldNotRetryPermanentMessagingFailure(
            int attempts
    ) {

        givenClaimedNotification(attempts);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenMessagingFailure(false);

        useCase.processNext();

        verifyPermanentFailure();
    }

    @Test
    void shouldPermanentlyFailAfterFifthAttempt() {

        givenClaimedNotification(5);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenMessagingFailure(true);

        useCase.processNext();

        verifyPermanentFailure();
    }

    @Test
    void shouldRetryUnexpectedMessagingFailure() {

        givenClaimedNotification(2);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        when(messagingServicePort.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        )).thenThrow(
                new IllegalStateException(
                        "Unexpected messaging failure"
                )
        );

        useCase.processNext();

        verifyRetryAfter(60);
    }

    @Test
    void shouldStopRetryingUnexpectedFailureAtMaximumAttempts() {

        givenClaimedNotification(5);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        when(messagingServicePort.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        )).thenThrow(
                new IllegalStateException(
                        "Unexpected messaging failure"
                )
        );

        useCase.processNext();

        verifyPermanentFailure();
    }

    // ==========================================
    // PERSISTENCE FAILURES
    // ==========================================

    @Test
    void shouldPropagateClaimFailureWithoutCallingExternalServices() {

        var failure = new IllegalStateException(
                "Notification storage unavailable"
        );

        when(persistencePort.claimNext(
                NOW,
                LEASE_UNTIL,
                MAX_ATTEMPTS
        )).thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        useCase::processNext
                )
        );

        verifyNoInteractions(
                deliveryPinPort,
                customerContactPort,
                messagingServicePort
        );

        verify(persistencePort, never())
                .markSent(any(), any(), any(), any());

        verify(persistencePort, never())
                .markFailed(any(), any(), any());
    }

    @Test
    void shouldNotRegisterMessagingFailureWhenMarkSentFails() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenAcceptedMessage();

        var failure = new IllegalStateException(
                "Could not persist accepted message"
        );

        when(persistencePort.markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        )).thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        useCase::processNext
                )
        );

        verify(persistencePort, never())
                .markFailed(any(), any(), any());

        verify(messagingServicePort, times(1))
                .sendOrderReady(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        PHONE_NUMBER,
                        PIN
                );
    }

    @Test
    void shouldPropagateFailureWhenRetryCannotBePersisted() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenMessagingFailure(true);

        var failure = new IllegalStateException(
                "Could not persist retry"
        );

        when(persistencePort.markFailed(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                NOW.plusSeconds(30)
        )).thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        useCase::processNext
                )
        );

        verify(persistencePort, never())
                .markSent(any(), any(), any(), any());
    }

    // ==========================================
    // STALE LEASES
    // ==========================================

    @Test
    void shouldNotRetryImmediatelyWhenMarkSentRejectsStaleLease() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenAcceptedMessage();

        when(persistencePort.markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        )).thenReturn(false);

        assertDoesNotThrow(useCase::processNext);

        verify(persistencePort).markSent(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                MESSAGE_SID,
                NOW
        );

        verify(persistencePort, never())
                .markFailed(any(), any(), any());

        verify(messagingServicePort, times(1))
                .sendOrderReady(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        PHONE_NUMBER,
                        PIN
                );
    }

    @Test
    void shouldNotOverwriteNotificationWhenRetryRejectsStaleLease() {

        givenClaimedNotification(1);

        givenDecryptedPin();

        givenCustomerPhoneNumber();

        givenMessagingFailure(true);

        when(persistencePort.markFailed(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                NOW.plusSeconds(30)
        )).thenReturn(false);

        assertDoesNotThrow(useCase::processNext);

        verify(persistencePort, times(1))
                .markFailed(
                        NOTIFICATION_ID,
                        LEASE_TOKEN,
                        NOW.plusSeconds(30)
                );

        verify(persistencePort, never())
                .markSent(any(), any(), any(), any());
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private void givenClaimedNotification(int attempts) {

        ClaimedOrderNotification notification =
                new ClaimedOrderNotification(
                        NOTIFICATION_ID,
                        ORDER_ID,
                        CUSTOMER_ID,
                        ENCRYPTED_PIN,
                        LEASE_TOKEN,
                        attempts
                );

        when(persistencePort.claimNext(
                NOW,
                LEASE_UNTIL,
                MAX_ATTEMPTS
        )).thenReturn(Optional.of(notification));
    }

    private void givenDecryptedPin() {

        when(deliveryPinPort.decrypt(
                ORDER_ID,
                ENCRYPTED_PIN
        )).thenReturn(PIN);
    }

    private void givenCustomerPhoneNumber() {

        when(customerContactPort
                .getCustomerPhoneNumber(CUSTOMER_ID))
                .thenReturn(PHONE_NUMBER);
    }

    private void givenAcceptedMessage() {

        when(messagingServicePort.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        )).thenReturn(MESSAGE_SID);
    }

    private void givenMessagingFailure(boolean retryable) {

        when(messagingServicePort.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        )).thenThrow(
                new NotificationIntegrationException(
                        "Messaging request failed",
                        retryable
                )
        );
    }

    private void verifyRetryAfter(long seconds) {

        verify(persistencePort).markFailed(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                NOW.plusSeconds(seconds)
        );

        verify(persistencePort, never())
                .markSent(any(), any(), any(), any());
    }

    private void verifyPermanentFailure() {

        verify(persistencePort).markFailed(
                NOTIFICATION_ID,
                LEASE_TOKEN,
                null
        );

        verify(persistencePort, never())
                .markSent(any(), any(), any(), any());
    }
}