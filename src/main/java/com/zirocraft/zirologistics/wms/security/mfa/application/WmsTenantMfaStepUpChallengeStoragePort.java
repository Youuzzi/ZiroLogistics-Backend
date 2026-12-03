package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Transaction-bound persistence boundary for one-time tenant MFA challenges.
 * Challenge handles are opaque public UUIDs. The non-secret public reference and a SHA-256
 * digest are stored; raw challenge material and TOTP codes are never persisted. All operations
 * must participate in the caller transaction.
 */
public interface WmsTenantMfaStepUpChallengeStoragePort {
    boolean createChallenge(
            UUID publicId,
            byte[] challengeDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose,
            Instant createdAt,
            Instant expiresAt);

    Optional<WmsTenantMfaStepUpChallenge> findChallenge(
            byte[] challengeDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose);

    boolean recordFailedAttempt(
            byte[] challengeDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose,
            Instant attemptedAt);

    boolean consumeChallenge(
            byte[] challengeDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose,
            Instant consumedAt);
}
