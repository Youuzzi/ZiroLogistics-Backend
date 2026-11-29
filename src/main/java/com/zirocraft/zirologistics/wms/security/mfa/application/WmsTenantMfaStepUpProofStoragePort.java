package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Instant;

/**
 * Purpose- and identity-bound persistence boundary for tenant MFA step-up proofs.
 * Callers must invoke both operations inside the protected business transaction.
 */
public interface WmsTenantMfaStepUpProofStoragePort {

    boolean storeProof(
            byte[] proofDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose,
            Instant verifiedAt,
            Instant expiresAt);

    boolean consumeProof(
            byte[] proofDigest,
            long userId,
            long tenantId,
            long membershipId,
            long credentialVersion,
            String purpose,
            Instant consumedAt);
}
