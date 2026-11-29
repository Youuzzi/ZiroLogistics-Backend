package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence boundary for tenant TOTP recovery codes.
 *
 * Only keyed digests are accepted. Implementations must replace a factor's
 * recovery set atomically and consume a matching code at most once.
 */
public interface WmsTenantMfaRecoveryCodeStoragePort {

    /**
     * Replaces all codes for the exact active factor in one transaction.
     * A failure must leave the previous set unchanged.
     */
    boolean replaceRecoveryCodes(
            String userPublicId,
            UUID factorPublicId,
            List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> codes,
            Instant createdAt);

    /**
     * Atomically consumes one digest for the exact active factor and active
     * account. Returns false for unknown, consumed, revoked or mismatched codes.
     */
    boolean consumeRecoveryCode(
            String userPublicId,
            UUID factorPublicId,
            String digestKeyVersion,
            byte[] codeDigest,
            Instant consumedAt);
}
