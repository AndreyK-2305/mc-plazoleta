package com.pragma.plazoleta.domain.spi;

public interface IDeliveryPinPort {

    String generate();

    String hash(Long orderId, String pin);

    byte[] encrypt(Long orderId, String pin);

    String decrypt(Long orderId, byte[] encryptedPin);

    boolean matches(Long orderId, String pin, String storedHash);
}