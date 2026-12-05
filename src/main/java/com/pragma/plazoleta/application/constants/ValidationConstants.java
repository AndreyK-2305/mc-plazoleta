package com.pragma.plazoleta.application.constants;

public final class ValidationConstants {

    public static final int BCRYPT_MAX_PASSWORD_BYTES = 72;
    public static final int MAX_PHONE_NUMBER_LENGTH = 13;
    public static final int MAX_TEXT_LENGTH = 255;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    public static final int MAX_URL_LENGTH = 2048;
    public static final int PIN_LENGTH = 6;
    public static final String PIN_PATTERN = "\\d{6}";
    public static final String DIGITS_PATTERN = "^\\d+$";
    public static final String PHONE_NUMBER_PATTERN = "^\\+?\\d+$";
    public static final String NON_BLANK_PATTERN = "(?s).*[^\\p{javaWhitespace}].*";

    private ValidationConstants() {
    }
}
