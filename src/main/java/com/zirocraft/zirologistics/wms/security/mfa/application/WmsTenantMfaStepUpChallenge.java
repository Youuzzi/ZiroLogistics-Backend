package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persisted, identity- and purpose-bound tenant step-up challenge metadata. */
public record WmsTenantMfaStepUpChallenge(
        UUID publicId,
        long userId,
        long tenantId,
        long membershipId,
        long credentialVersion,
        String purpose,
        Instant createdAt,
        Instant expiresAt,
        int attemptCount,
        Instant consumedAt,
        Instant revokedAt) {
    public WmsTenantMfaStepUpChallenge {
        Objects.requireNonNull(publicId, "publicId must not be null");
        Objects.requireNonNull(purpose, "purpose must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (userId < 1 || tenantId < 1 || membershipId < 1 || credentialVersion < 0
                || purpose.isBlank() || attemptCount < 0 || attemptCount > 10
                || !expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("Tenant MFA step-up challenge is invalid");
        }
    }
}
