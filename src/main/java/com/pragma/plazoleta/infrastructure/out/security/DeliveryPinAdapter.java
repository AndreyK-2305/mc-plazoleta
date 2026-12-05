package com.pragma.plazoleta.infrastructure.out.security;

import com.pragma.plazoleta.infrastructure.constants.DeliveryPinConstants;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.security.MessageDigest;

public class DeliveryPinAdapter implements IDeliveryPinPort {

    private final SecureRandom secureRandom =
            new SecureRandom();

    private final SecretKeySpec hmacKey;

    private final SecretKeySpec encryptionKey;

    @Override
    public String generate() {

        return String.format(
                Locale.ROOT,
                "%06d",
                secureRandom.nextInt(1_000_000)
        );
    }

    @Override
    public String hash(Long orderId, String pin) {

        validatePin(pin);

        byte[] context = orderContext(orderId);

        try {

            Mac mac = Mac.getInstance(DeliveryPinConstants.HMAC_ALGORITHM);

            mac.init(hmacKey);

            mac.update(context);

            byte[] result = mac.doFinal(
                    pin.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(result);

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Could not calculate delivery PIN verifier",
                    exception
            );
        }
    }

    @Override
    public boolean matches(
            Long orderId,
            String pin,
            String storedHash
    ) {

        if (storedHash == null
                || !storedHash.matches("[0-9a-f]{64}")) {
            return false;
        }

        String calculatedHash = hash(orderId, pin);

        return MessageDigest.isEqual(
                HexFormat.of().parseHex(calculatedHash),
                HexFormat.of().parseHex(storedHash)
        );
    }

    @Override
    public byte[] encrypt(Long orderId, String pin) {

        validatePin(pin);

        byte[] context = orderContext(orderId);

        byte[] iv = new byte[DeliveryPinConstants.IV_LENGTH];

        secureRandom.nextBytes(iv);

        try {

            Cipher cipher = Cipher.getInstance(
                    DeliveryPinConstants.CIPHER_ALGORITHM
            );

            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    encryptionKey,
                    new GCMParameterSpec(DeliveryPinConstants.TAG_LENGTH, iv)
            );

            cipher.updateAAD(context);

            byte[] encrypted = cipher.doFinal(
                    pin.getBytes(StandardCharsets.UTF_8)
            );

            return ByteBuffer
                    .allocate(iv.length + encrypted.length)
                    .put(iv)
                    .put(encrypted)
                    .array();

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Could not encrypt delivery PIN",
                    exception
            );
        }
    }

    @Override
    public String decrypt(
            Long orderId,
            byte[] encryptedPin
    ) {

        byte[] context = orderContext(orderId);

        int expectedLength =
                DeliveryPinConstants.IV_LENGTH + 6 + (DeliveryPinConstants.TAG_LENGTH / 8);

        if (encryptedPin == null
                || encryptedPin.length != expectedLength) {

            throw new IllegalArgumentException(
                    "Invalid encrypted delivery PIN"
            );
        }

        byte[] iv = Arrays.copyOfRange(
                encryptedPin,
                0,
                DeliveryPinConstants.IV_LENGTH
        );

        byte[] encrypted = Arrays.copyOfRange(
                encryptedPin,
                DeliveryPinConstants.IV_LENGTH,
                encryptedPin.length
        );

        try {

            Cipher cipher = Cipher.getInstance(
                    DeliveryPinConstants.CIPHER_ALGORITHM
            );

            cipher.init(
                    Cipher.DECRYPT_MODE,
                    encryptionKey,
                    new GCMParameterSpec(DeliveryPinConstants.TAG_LENGTH, iv)
            );

            cipher.updateAAD(context);

            byte[] decrypted = cipher.doFinal(encrypted);

            String pin = new String(
                    decrypted,
                    StandardCharsets.UTF_8
            );

            validatePin(pin);

            return pin;

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Could not decrypt delivery PIN",
                    exception
            );
        }
    }

    public DeliveryPinAdapter(
            String hmacKey,
            String encryptionKey
    ) {

        byte[] decodedHmacKey = decodeKey(hmacKey);

        byte[] decodedEncryptionKey = decodeKey(encryptionKey);

        if (Arrays.equals(decodedHmacKey, decodedEncryptionKey)) {
            throw new IllegalArgumentException(
                    "Delivery PIN keys must be different"
            );
        }

        this.hmacKey = new SecretKeySpec(
                decodedHmacKey,
                DeliveryPinConstants.HMAC_ALGORITHM
        );

        this.encryptionKey = new SecretKeySpec(
                decodedEncryptionKey,
                "AES"
        );
    }

    private static byte[] decodeKey(String encodedKey) {

        if (encodedKey == null || encodedKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Delivery PIN key must be configured"
            );
        }

        byte[] decodedKey = Base64.getDecoder()
                .decode(encodedKey);

        if (decodedKey.length != DeliveryPinConstants.KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Delivery PIN key must contain 32 bytes"
            );
        }

        return decodedKey;
    }

    private static byte[] orderContext(Long orderId) {

        if (orderId == null || orderId <= 0) {
            throw new IllegalArgumentException(
                    "Order ID must be positive"
            );
        }

        return ByteBuffer.allocate(Long.BYTES)
                .putLong(orderId)
                .array();
    }

    private static void validatePin(String pin) {

        if (pin == null || !pin.matches("[0-9]{6}")) {
            throw new IllegalArgumentException(
                    "Delivery PIN must contain six digits"
            );
        }
    }

}