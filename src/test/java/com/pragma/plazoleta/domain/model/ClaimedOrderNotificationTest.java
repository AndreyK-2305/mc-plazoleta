package com.pragma.plazoleta.domain.model;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClaimedOrderNotificationTest {

    private static final UUID NOTIFICATION_ID =
            UUID.randomUUID();

    private static final UUID LEASE_TOKEN =
            UUID.randomUUID();

    @Test
    void shouldPreserveNotificationData() {

        byte[] encryptedPin = {1, 2, 3};

        ClaimedOrderNotification notification =
                createNotification(encryptedPin);

        assertEquals(
                NOTIFICATION_ID,
                notification.notificationId()
        );

        assertEquals(12L, notification.orderId());

        assertEquals(4L, notification.customerId());

        assertEquals(
                LEASE_TOKEN,
                notification.leaseToken()
        );

        assertEquals(1, notification.attempts());

        assertArrayEquals(
                encryptedPin,
                notification.encryptedPin()
        );
    }

    @Test
    void shouldProtectEncryptedPinFromExternalModification() {

        byte[] encryptedPin = {1, 2, 3};

        ClaimedOrderNotification notification =
                createNotification(encryptedPin);

        encryptedPin[0] = 99;

        assertArrayEquals(
                new byte[]{1, 2, 3},
                notification.encryptedPin()
        );
    }

    @Test
    void shouldReturnDefensiveCopyOfEncryptedPin() {

        ClaimedOrderNotification notification =
                createNotification(
                        new byte[]{1, 2, 3}
                );

        byte[] retrievedPin =
                notification.encryptedPin();

        retrievedPin[0] = 99;

        assertArrayEquals(
                new byte[]{1, 2, 3},
                notification.encryptedPin()
        );
    }

    @Test
    void shouldReturnIndependentArraysOnEachAccess() {

        ClaimedOrderNotification notification =
                createNotification(
                        new byte[]{1, 2, 3}
                );

        assertNotSame(
                notification.encryptedPin(),
                notification.encryptedPin()
        );
    }

    private ClaimedOrderNotification createNotification(
            byte[] encryptedPin
    ) {

        return new ClaimedOrderNotification(
                NOTIFICATION_ID,
                12L,
                4L,
                encryptedPin,
                LEASE_TOKEN,
                1
        );
    }

    @Test
    void shouldCompareNotificationsByArrayContent() {

        var first = createNotification(new byte[]{1, 2, 3});

        var second = createNotification(new byte[]{1, 2, 3});

        assertEquals(first, second);

        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldRejectEqualityWhenEncryptedPinDiffers() {

        var first = createNotification(new byte[]{1, 2, 3});

        var second = createNotification(new byte[]{1, 2, 4});

        assertNotEquals(first, second);
    }
}