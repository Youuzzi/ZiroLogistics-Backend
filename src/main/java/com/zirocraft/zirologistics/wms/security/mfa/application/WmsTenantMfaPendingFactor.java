package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Encrypted pending TOTP material returned only to the enrollment application
 * service for confirmation. Ciphertext and nonce are defensively copied.
 */
public record WmsTenantMfaPendingFactor(
        long factorId,
        UUID factorPublicId,
        String encryptionKeyVersion,
        byte[] nonce,
        byte[] encryptedSeed,
        Instant expiresAt) {

    public WmsTenantMfaPendingFactor {
        if (factorId < 1) {
            throw new IllegalArgumentException("factorId must be positive");
        }
        Objects.requireNonNull(factorPublicId, "factorPublicId must not be null");
        if (encryptionKeyVersion == null || encryptionKeyVersion.isBlank()) {
            throw new IllegalArgumentException("encryptionKeyVersion must not be blank");
        }
        nonce = Objects.requireNonNull(nonce, "nonce must not be null").clone();
        encryptedSeed = Objects.requireNonNull(encryptedSeed, "encryptedSeed must not be null").clone();
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (nonce.length != 12 || encryptedSeed.length < 16 || encryptedSeed.length > 512) {
            throw new IllegalArgumentException("Encrypted TOTP seed material is invalid");
        }
    }

    @Override
    public byte[] nonce() {
        return nonce.clone();
    }

    @Override
    public byte[] encryptedSeed() {
        return encryptedSeed.clone();
    }
}
