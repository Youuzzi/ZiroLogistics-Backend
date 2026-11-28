package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;
import java.util.UUID;
import java.util.Optional;

/**
 * Persistence boundary for the tenant TOTP factor enrollment lifecycle.
 * Implementations must keep pending factors unusable until a valid TOTP step
 * is atomically accepted during activation.
 */
public interface WmsTenantMfaFactorLifecyclePort {

    long createPendingFactor(
            String userPublicId,
            UUID factorPublicId,
            String encryptionKeyVersion,
            byte[] nonce,
            byte[] encryptedSeed,
            Instant createdAt,
            Instant expiresAt);

    /**
     * Loads unexpired encrypted material for the exact active account and
     * pending factor. Plaintext seed material must only be produced in memory
     * by the application service and must never be returned by persistence.
     */
    Optional<WmsTenantMfaPendingFactor> findPendingFactor(
            String userPublicId,
            UUID factorPublicId,
            Instant now);

    boolean activatePendingFactor(
            String userPublicId,
            UUID factorPublicId,
            long matchedTimeStep,
            Instant activatedAt);

    boolean revokeFactor(
            String userPublicId,
            UUID factorPublicId,
            Instant revokedAt);
}
