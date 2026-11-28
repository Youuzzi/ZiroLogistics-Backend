package com.zirocraft.zirologistics.wms.platform.identity.application;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlatformEmailOutboxPayloadCryptographyTest {
    private static byte[] key(int value) {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) value);
        return key;
    }

    @Test
    void encryptsAndDecryptsPayloadWithAuthenticatedContext() {
        var crypto = new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, key(1)));
        byte[] plaintext = "one-time enrollment payload".getBytes(StandardCharsets.UTF_8);

        var encrypted = crypto.encrypt("OWNER_ENROLLMENT", "owner@example.test", plaintext);

        assertEquals(1, encrypted.keyVersion());
        assertEquals(12, encrypted.nonce().length);
        assertEquals(plaintext.length + 16, encrypted.ciphertext().length);
        assertArrayEquals(plaintext,
                crypto.decrypt("OWNER_ENROLLMENT", "owner@example.test", encrypted));
        assertFalse(Arrays.equals(plaintext, encrypted.ciphertext()));
    }

    @Test
    void bindsPayloadToMessageTypeRecipientAndKeyVersion() {
        var crypto = new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, key(2)));
        var encrypted = crypto.encrypt("OWNER_ENROLLMENT", "owner@example.test", new byte[]{1, 2, 3});

        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt("OWNER_ENROLLMENT", "other@example.test", encrypted));
        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt("OTHER_TYPE", "owner@example.test", encrypted));
        var unavailableKey = new PlatformEmailOutboxPayloadCryptography(2, Map.of(2, key(3)));
        assertThrows(IllegalArgumentException.class,
                () -> unavailableKey.decrypt("OWNER_ENROLLMENT", "owner@example.test", encrypted));
    }

    @Test
    void rejectsTamperingAndInvalidPayloadDimensions() {
        var crypto = new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, key(4)));
        var encrypted = crypto.encrypt("OWNER_ENROLLMENT", "owner@example.test", new byte[]{4, 5, 6});
        byte[] tampered = encrypted.ciphertext();
        tampered[0] ^= 1;

        var changed = new PlatformEmailOutboxPayloadCryptography.EncryptedPayload(
                encrypted.keyVersion(), encrypted.nonce(), tampered);
        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt("OWNER_ENROLLMENT", "owner@example.test", changed));
        assertThrows(IllegalArgumentException.class,
                () -> crypto.encrypt("OTHER_TYPE", "owner@example.test", new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> crypto.encrypt("OWNER_ENROLLMENT", " owner@example.test", new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformEmailOutboxPayloadCryptography.EncryptedPayload(1, new byte[11], new byte[17]));
    }

    @Test
    void supportsRetainedKeysAcrossRotationAndRejectsRetiredVersions() {
        byte[] oldKey = key(5);
        var old = new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, oldKey));
        var encrypted = old.encrypt("OWNER_ENROLLMENT", "owner@example.test", new byte[]{9});

        var rotated = new PlatformEmailOutboxPayloadCryptography(2, Map.of(1, oldKey, 2, key(6)));
        assertArrayEquals(new byte[]{9},
                rotated.decrypt("OWNER_ENROLLMENT", "owner@example.test", encrypted));
        var retired = new PlatformEmailOutboxPayloadCryptography(2, Map.of(2, key(6)));
        assertThrows(IllegalArgumentException.class,
                () -> retired.decrypt("OWNER_ENROLLMENT", "owner@example.test", encrypted));
    }

    @Test
    void validatesKeyRingAndPayloadBounds() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, new byte[31])));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformEmailOutboxPayloadCryptography(2, Map.of(1, key(1))));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformEmailOutboxPayloadCryptography(1, Map.of(1, key(1)))
                        .encrypt("OWNER_ENROLLMENT", "owner@example.test", new byte[0]));
    }
}
