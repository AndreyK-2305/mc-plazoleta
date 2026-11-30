package com.pragma.plazoleta.domain.model;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

public record ClaimedOrderNotification(
        UUID notificationId,
        Long orderId,
        Long customerId,
        byte[] encryptedPin,
        UUID leaseToken,
        int attempts
) {

    public ClaimedOrderNotification {
        encryptedPin = encryptedPin.clone();
    }

    @Override
    public byte[] encryptedPin() {
        return encryptedPin.clone();
    }

    @Override
    public boolean equals(Object object) {

        if (this == object) {
            return true;
        }

        if (!(object instanceof ClaimedOrderNotification(
                UUID otherNotificationId,
                Long otherOrderId,
                Long otherCustomerId,
                byte[] otherEncryptedPin,
                UUID otherLeaseToken,
                int otherAttempts
        ))) {
            return false;
        }

        return attempts == otherAttempts
                && Objects.equals(notificationId, otherNotificationId)
                && Objects.equals(orderId, otherOrderId)
                && Objects.equals(customerId, otherCustomerId)
                && Objects.equals(leaseToken, otherLeaseToken)
                && Arrays.equals(encryptedPin, otherEncryptedPin);
    }

    @Override
    public int hashCode() {

        int result = Objects.hash(
                notificationId,
                orderId,
                customerId,
                leaseToken,
                attempts
        );

        return 31 * result + Arrays.hashCode(encryptedPin);
    }

    @Override
    public String toString() {

        return "ClaimedOrderNotification[" +
                "notificationId=" + notificationId +
                ", orderId=" + orderId +
                ", customerId=" + customerId +
                ", encryptedPin=REDACTED" +
                ", leaseToken=REDACTED" +
                ", attempts=" + attempts +
                "]";
    }
}