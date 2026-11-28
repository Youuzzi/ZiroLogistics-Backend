package com.zirocraft.zirologistics.wms.platform.identity.application;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlatformMfaSecretCryptographyTest {
    private static byte[] key(int value) {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) value);
        return key;
    }

    @Test
    void generatesTwentyByteSecretsAndProtectsThemWithAuthenticatedEncryption() {
        PlatformMfaSecretCryptography crypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, key(1))));
        UUID operatorId = UUID.randomUUID();
        byte[] secret = crypto.generateSecret();

        assertEquals(20, secret.length);
        PlatformMfaSecretCryptography.EncryptedSecret encrypted = crypto.encrypt(operatorId, secret);
        assertEquals(1, encrypted.keyVersion());
        assertEquals(12, encrypted.nonce().length);
        assertEquals(36, encrypted.ciphertext().length);
        assertFalse(Arrays.equals(secret, encrypted.ciphertext()));
        assertArrayEquals(secret, crypto.decrypt(operatorId, encrypted));
    }

    @Test
    void bindsCiphertextToOperatorPurposeAndKeyVersion() {
        PlatformMfaSecretCryptography crypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, key(1))));
        UUID operatorId = UUID.randomUUID();
        var encrypted = crypto.encrypt(operatorId, crypto.generateSecret());

        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt(UUID.randomUUID(), encrypted));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformMfaSecretCryptography(
                        new PlatformMfaKeyRing(2, Map.of(2, key(2))))
                        .decrypt(operatorId, encrypted));
    }

    @Test
    void rejectsTamperedNonceCiphertextAndInvalidPayloadDimensions() {
        PlatformMfaSecretCryptography crypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, key(1))));
        UUID operatorId = UUID.randomUUID();
        var encrypted = crypto.encrypt(operatorId, crypto.generateSecret());

        byte[] tamperedCiphertext = encrypted.ciphertext();
        tamperedCiphertext[0] ^= 1;
        var changedCiphertext = new PlatformMfaSecretCryptography.EncryptedSecret(
                encrypted.keyVersion(), encrypted.nonce(), tamperedCiphertext);
        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt(operatorId, changedCiphertext));

        byte[] tamperedNonce = encrypted.nonce();
        tamperedNonce[0] ^= 1;
        var changedNonce = new PlatformMfaSecretCryptography.EncryptedSecret(
                encrypted.keyVersion(), tamperedNonce, encrypted.ciphertext());
        assertThrows(IllegalArgumentException.class,
                () -> crypto.decrypt(operatorId, changedNonce));

        assertThrows(IllegalArgumentException.class,
                () -> new PlatformMfaSecretCryptography.EncryptedSecret(1, new byte[11], new byte[36]));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformMfaSecretCryptography.EncryptedSecret(0, new byte[12], new byte[36]));
    }

    @Test
    void supportsRetainedKeyVersionsAndUsesOnlyTheActiveVersionForNewSecrets() {
        byte[] oldKey = key(3);
        byte[] activeKey = key(4);
        UUID operatorId = UUID.randomUUID();
        byte[] secret = new byte[20];
        Arrays.fill(secret, (byte) 9);

        var oldCrypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, oldKey)));
        var oldCiphertext = oldCrypto.encrypt(operatorId, secret);

        var rotatedCrypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(2, Map.of(1, oldKey, 2, activeKey)));
        assertArrayEquals(secret, rotatedCrypto.decrypt(operatorId, oldCiphertext));
        var newCiphertext = rotatedCrypto.encrypt(operatorId, secret);
        assertEquals(2, newCiphertext.keyVersion());
        assertArrayEquals(secret, rotatedCrypto.decrypt(operatorId, newCiphertext));
    }

    @Test
    void usesFreshNoncesAndDefensivelyCopiesPayloadBytes() {
        PlatformMfaSecretCryptography crypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, key(5))));
        UUID operatorId = UUID.randomUUID();
        byte[] secret = crypto.generateSecret();
        var first = crypto.encrypt(operatorId, secret);
        var second = crypto.encrypt(operatorId, secret);

        assertFalse(Arrays.equals(first.nonce(), second.nonce()));
        byte[] exposedNonce = first.nonce();
        byte[] exposedCiphertext = first.ciphertext();
        Arrays.fill(exposedNonce, (byte) 0);
        Arrays.fill(exposedCiphertext, (byte) 0);
        assertArrayEquals(secret, crypto.decrypt(operatorId, first));
    }

    @Test
    void createsBase32ProvisioningUriWithoutPadding() {
        PlatformMfaSecretCryptography crypto = new PlatformMfaSecretCryptography(
                new PlatformMfaKeyRing(1, Map.of(1, key(6))));
        byte[] secret = crypto.generateSecret();
        String base32 = crypto.encodeBase32(secret);
        String uri = crypto.provisioningUri(secret, "operator@example.test", "Ziro Platform");

        assertEquals(32, base32.length());
        assertTrue(base32.matches("[A-Z2-7]+"));
        assertFalse(base32.contains("="));
        assertTrue(uri.startsWith("otpauth://totp/Ziro%20Platform:operator%40example.test?"));
        assertTrue(uri.contains("&algorithm=SHA1&digits=6&period=30"));
        assertThrows(IllegalArgumentException.class,
                () -> crypto.provisioningUri(secret, " ", "Ziro"));
        assertThrows(IllegalArgumentException.class,
                () -> crypto.encodeBase32(new byte[19]));
    }

    @Test
    void keyRingDefensivelyCopiesKeyMaterialAndRejectsInvalidConfiguration() {
        byte[] supplied = key(7);
        PlatformMfaKeyRing ring = new PlatformMfaKeyRing(1, Map.of(1, supplied));
        Arrays.fill(supplied, (byte) 0);
        byte[] exposed = ring.keyFor(1);
        Arrays.fill(exposed, (byte) 0);
        assertArrayEquals(key(7), ring.keyFor(1));

        assertThrows(IllegalArgumentException.class,
                () -> new PlatformMfaKeyRing(2, Map.of(1, key(1))));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformMfaKeyRing(1, Map.of(1, new byte[31])));
        assertThrows(IllegalArgumentException.class,
                () -> ring.keyFor(2));
    }
}
