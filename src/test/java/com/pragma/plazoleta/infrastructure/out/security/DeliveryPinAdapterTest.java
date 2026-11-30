package com.pragma.plazoleta.infrastructure.out.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class DeliveryPinAdapterTest {

    private static final Long ORDER_ID = 1L;

    private static final Long OTHER_ORDER_ID = 2L;

    private static final String PIN = "038192";

    private static final String HMAC_KEY = createKey("h");

    private static final String ENCRYPTION_KEY = createKey("e");

    private DeliveryPinAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new DeliveryPinAdapter(
                HMAC_KEY,
                ENCRYPTION_KEY
        );
    }

    // ==========================================
    // KEY CONFIGURATION
    // ==========================================

    @Test
    void shouldCreateAdapterWithValidIndependentKeys() {

        assertDoesNotThrow(() ->
                new DeliveryPinAdapter(
                        HMAC_KEY,
                        ENCRYPTION_KEY
                )
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "invalid-base64!", "YWJj"})
    void shouldRejectInvalidHmacKey(String key) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DeliveryPinAdapter(
                        key,
                        ENCRYPTION_KEY
                )
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "invalid-base64!", "YWJj"})
    void shouldRejectInvalidEncryptionKey(String key) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DeliveryPinAdapter(
                        HMAC_KEY,
                        key
                )
        );
    }

    @Test
    void shouldRejectIdenticalKeys() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DeliveryPinAdapter(
                        HMAC_KEY,
                        HMAC_KEY
                )
        );
    }

    // ==========================================
    // PIN GENERATION
    // ==========================================

    @Test
    void shouldGenerateSixDigitPins() {

        for (int i = 0; i < 1000; i++) {

            String pin = adapter.generate();

            assertNotNull(pin);

            assertEquals(6, pin.length());

            assertTrue(pin.matches("[0-9]{6}"));
        }
    }

    // ==========================================
    // HMAC
    // ==========================================

    @Test
    void shouldGenerateHexadecimalHashWith64Characters() {

        String hash = adapter.hash(ORDER_ID, PIN);

        assertNotNull(hash);

        assertEquals(64, hash.length());

        assertTrue(hash.matches("[0-9a-f]{64}"));
    }

    @Test
    void shouldGenerateSameHashForSameOrderAndPin() {

        String firstHash = adapter.hash(ORDER_ID, PIN);

        String secondHash = adapter.hash(ORDER_ID, PIN);

        assertEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashesForDifferentPins() {

        String firstHash = adapter.hash(
                ORDER_ID,
                PIN
        );

        String secondHash = adapter.hash(
                ORDER_ID,
                "123456"
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashesForDifferentOrders() {

        String firstHash = adapter.hash(
                ORDER_ID,
                PIN
        );

        String secondHash = adapter.hash(
                OTHER_ORDER_ID,
                PIN
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashesWithDifferentHmacKeys() {

        DeliveryPinAdapter anotherAdapter =
                new DeliveryPinAdapter(
                        createKey("x"),
                        ENCRYPTION_KEY
                );

        assertNotEquals(
                adapter.hash(ORDER_ID, PIN),
                anotherAdapter.hash(ORDER_ID, PIN)
        );
    }

    @Test
    void shouldPreserveHashAfterAdapterRecreation() {

        DeliveryPinAdapter anotherAdapter =
                new DeliveryPinAdapter(
                        HMAC_KEY,
                        ENCRYPTION_KEY
                );

        assertEquals(
                adapter.hash(ORDER_ID, PIN),
                anotherAdapter.hash(ORDER_ID, PIN)
        );
    }

    // ==========================================
    // AES-GCM ENCRYPTION
    // ==========================================

    @Test
    void shouldProduceEncryptedPayloadWithExpectedLength() {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        assertNotNull(encrypted);

        assertEquals(34, encrypted.length);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "000000",
            "000001",
            "038192",
            "123456",
            "999999"
    })
    void shouldEncryptAndDecryptPinWithoutLosingDigits(
            String pin
    ) {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                pin
        );

        String decrypted = adapter.decrypt(
                ORDER_ID,
                encrypted
        );

        assertEquals(pin, decrypted);
    }

    @Test
    void shouldGenerateDifferentCiphertextsForSameOrderAndPin() {

        byte[] firstEncrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        byte[] secondEncrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        assertFalse(
                Arrays.equals(firstEncrypted, secondEncrypted)
        );

        assertEquals(
                PIN,
                adapter.decrypt(ORDER_ID, firstEncrypted)
        );

        assertEquals(
                PIN,
                adapter.decrypt(ORDER_ID, secondEncrypted)
        );
    }

    @Test
    void shouldDecryptPinAfterAdapterRecreation() {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        DeliveryPinAdapter anotherAdapter =
                new DeliveryPinAdapter(
                        HMAC_KEY,
                        ENCRYPTION_KEY
                );

        assertEquals(
                PIN,
                anotherAdapter.decrypt(ORDER_ID, encrypted)
        );
    }

    @Test
    void shouldRejectDecryptionForDifferentOrder() {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        assertThrows(
                IllegalStateException.class,
                () -> adapter.decrypt(
                        OTHER_ORDER_ID,
                        encrypted
                )
        );
    }

    @Test
    void shouldRejectDecryptionWithDifferentEncryptionKey() {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        DeliveryPinAdapter anotherAdapter =
                new DeliveryPinAdapter(
                        HMAC_KEY,
                        createKey("x")
                );

        assertThrows(
                IllegalStateException.class,
                () -> anotherAdapter.decrypt(
                        ORDER_ID,
                        encrypted
                )
        );
    }

    // ==========================================
    // TAMPERING DETECTION
    // ==========================================

    @ParameterizedTest
    @ValueSource(ints = {0, 11, 12, 17, 18, 33})
    void shouldRejectTamperedEncryptedPayload(int position) {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        encrypted[position] ^= 1;

        assertThrows(
                IllegalStateException.class,
                () -> adapter.decrypt(
                        ORDER_ID,
                        encrypted
                )
        );
    }

    @Test
    void shouldRejectNullEncryptedPayload() {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.decrypt(
                        ORDER_ID,
                        null
                )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 12, 33, 35, 128})
    void shouldRejectInvalidEncryptedPayloadLength(int length) {

        byte[] encrypted = new byte[length];

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.decrypt(
                        ORDER_ID,
                        encrypted
                )
        );
    }

    // ==========================================
    // INPUT VALIDATION
    // ==========================================

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "",
            " ",
            "12345",
            "1234567",
            "abcdef",
            "12345a",
            "-12345",
            "12 345"
    })
    void shouldRejectInvalidPinDuringHashing(String pin) {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.hash(ORDER_ID, pin)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "",
            " ",
            "12345",
            "1234567",
            "abcdef",
            "12345a",
            "-12345",
            "12 345"
    })
    void shouldRejectInvalidPinDuringEncryption(String pin) {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.encrypt(ORDER_ID, pin)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidOrderIdDuringHashing(Long orderId) {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.hash(orderId, PIN)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidOrderIdDuringEncryption(Long orderId) {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.encrypt(orderId, PIN)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidOrderIdDuringDecryption(Long orderId) {

        byte[] encrypted = adapter.encrypt(
                ORDER_ID,
                PIN
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.decrypt(
                        orderId,
                        encrypted
                )
        );
    }

    @Test
    void shouldMatchCorrectDeliveryPin() {

        String hash = adapter.hash(ORDER_ID, PIN);

        assertTrue(adapter.matches(ORDER_ID, PIN, hash));
    }

    @Test
    void shouldRejectIncorrectDeliveryPin() {

        String hash = adapter.hash(ORDER_ID, PIN);

        assertFalse(adapter.matches(ORDER_ID, "123456", hash));
    }

    @Test
    void shouldRejectPinFromDifferentOrder() {

        String hash = adapter.hash(ORDER_ID, PIN);

        assertFalse(adapter.matches(OTHER_ORDER_ID, PIN, hash));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "invalid-hash"})
    void shouldRejectInvalidStoredHash(String hash) {

        assertFalse(adapter.matches(ORDER_ID, PIN, hash));
    }

    private static String createKey(String character) {

        return Base64.getEncoder()
                .encodeToString(
                        character.repeat(32)
                                .getBytes(StandardCharsets.UTF_8)
                );
    }
}