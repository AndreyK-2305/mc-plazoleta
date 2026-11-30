package com.pragma.plazoleta.infrastructure.input.scheduler;

import com.pragma.plazoleta.domain.api.IOrderNotificationServicePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith({
        MockitoExtension.class,
        OutputCaptureExtension.class
})
class OrderNotificationSchedulerTest {

    @Mock
    private IOrderNotificationServicePort servicePort;

    private OrderNotificationScheduler scheduler;

    @BeforeEach
    void setUp() {

        scheduler = new OrderNotificationScheduler(
                servicePort
        );
    }

    @Test
    void shouldDelegateProcessingToServicePort() {

        scheduler.processNotifications();

        verify(servicePort).processNext();

        verifyNoMoreInteractions(servicePort);
    }

    @Test
    void shouldHandleProcessingFailureWithoutPropagatingException() {

        doThrow(
                new IllegalStateException(
                        "Notification processing failed"
                )
        ).when(servicePort).processNext();

        assertDoesNotThrow(
                scheduler::processNotifications
        );

        verify(servicePort).processNext();
    }

    @Test
    void shouldContinueProcessingAfterPreviousFailure() {

        doThrow(new IllegalStateException("Temporary failure"))
                .doNothing()
                .when(servicePort)
                .processNext();

        assertDoesNotThrow(
                scheduler::processNotifications
        );

        assertDoesNotThrow(
                scheduler::processNotifications
        );

        verify(servicePort, times(2))
                .processNext();
    }

    @Test
    void shouldNotExposeSensitiveExceptionDetails(
            CapturedOutput output
    ) {

        String sensitiveDetails =
                "PIN=038192 phone=3001234567 token=secret-test-token";

        doThrow(
                new IllegalStateException(sensitiveDetails)
        ).when(servicePort).processNext();

        scheduler.processNotifications();

        String logs = output.getAll();

        assertTrue(
                logs.contains(
                        "Order notification processing failed"
                )
        );

        assertTrue(
                logs.contains("IllegalStateException")
        );

        assertFalse(logs.contains("038192"));

        assertFalse(logs.contains("3001234567"));

        assertFalse(logs.contains("secret-test-token"));
    }
}