package com.zirocraft.zirologistics.wms.security.mfa.application;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WmsTenantMfaPendingFactorTest {

    @Test
    void copiesEncryptedMaterialOnConstructionAndAccess() {
        byte[] nonce = new byte[12];
        byte[] ciphertext = new byte[36];
        nonce[0] = 1;
        ciphertext[0] = 2;

        WmsTenantMfaPendingFactor factor = new WmsTenantMfaPendingFactor(
                1L, UUID.randomUUID(), "v1", nonce, ciphertext,
                Instant.parse("2026-11-28T10:10:00Z"));

        nonce[0] = 9;
        ciphertext[0] = 9;
        assertEquals(1, factor.nonce()[0]);
        assertEquals(2, factor.encryptedSeed()[0]);

        byte[] returnedNonce = factor.nonce();
        byte[] returnedCiphertext = factor.encryptedSeed();
        returnedNonce[0] = 8;
        returnedCiphertext[0] = 8;
        assertEquals(1, factor.nonce()[0]);
        assertEquals(2, factor.encryptedSeed()[0]);
    }

    @Test
    void rejectsMalformedEncryptedMaterial() {
        assertThrows(IllegalArgumentException.class, () -> new WmsTenantMfaPendingFactor(
                1L, UUID.randomUUID(), "v1", new byte[11], new byte[36], Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> new WmsTenantMfaPendingFactor(
                1L, UUID.randomUUID(), "v1", new byte[12], new byte[15], Instant.now()));
    }
}
