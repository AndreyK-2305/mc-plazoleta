package com.pragma.plazoleta.infrastructure.constants;

public final class DeliveryPinConstants {

    public static final String HMAC_ALGORITHM = "HmacSHA256";
    public static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    public static final int IV_LENGTH = 12;
    public static final int TAG_LENGTH = 128;
    public static final int KEY_LENGTH = 32;

    private DeliveryPinConstants() {
    }
}
