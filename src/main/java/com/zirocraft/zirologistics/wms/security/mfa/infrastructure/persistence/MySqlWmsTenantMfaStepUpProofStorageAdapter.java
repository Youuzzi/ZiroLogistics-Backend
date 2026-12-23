package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpProofStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpPurpose;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * MySQL persistence for one-time tenant MFA step-up proofs.
 *
 * Proof creation and consumption are deliberately transaction-mandatory so a
 * caller can couple replay-watermark advancement or a privileged mutation with
 * proof persistence/consumption. The database update binds every identity and
 * credential dimension and permits exactly one successful consumer.
 */
public final class MySqlWmsTenantMfaStepUpProofStorageAdapter
        implements WmsTenantMfaStepUpProofStoragePort {

    private static final Duration MAX_PROOF_LIFETIME = Duration.ofMinutes(5);

    private static final Set<String> ALLOWED_PURPOSES = Set.of(
            "SINGLE_OPERATOR_ACTIVATION",
            "SINGLE_OPERATOR_DEACTIVATION",
            "SINGLE_OPERATOR_ROLE_SELECTION",
            "TENANT_GOVERNANCE_ROLE_CHANGE",
            "MFA_FACTOR_ENROLLMENT",
            "MFA_FACTOR_REVOCATION",
            "MFA_FACTOR_RECOVERY",
            WmsTenantMfaStepUpPurpose.WMS_INVENTORY_POST.name(),
            WmsTenantMfaStepUpPurpose.WMS_OUTBOUND_SHIPMENT_ALLOCATE.name(),
            WmsTenantMfaStepUpPurpose.WMS_PICKING_CONFIRM.name(),
            WmsTenantMfaStepUpPurpose.WMS_PUTAWAY_CONFIRM.name(),
            WmsTenantMfaStepUpPurpose.WMS_REPLENISHMENT_TASK_CONFIRM.name());

    private final JdbcTemplate jdbc;

    public MySqlWmsTenantMfaStepUpProofStorageAdapter(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
    }

    @Override
    public boolean storeProof(byte[] proofDigest, long userId, long tenantId, long membershipId,
                              long credentialVersion, String purpose, Instant verifiedAt, Instant expiresAt) {
        requireTransaction();
        validate(proofDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        Objects.requireNonNull(verifiedAt, "verifiedAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (!expiresAt.isAfter(verifiedAt) || expiresAt.isAfter(verifiedAt.plus(MAX_PROOF_LIFETIME))) {
            throw new IllegalArgumentException("Step-up proof expiry must be within five minutes");
        }
        return jdbc.update("""
                INSERT INTO wms_tenant_mfa_step_up_proofs
                    (proof_digest, user_id, tenant_id, membership_id, credential_version,
                     purpose, verified_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, proofDigest.clone(), userId, tenantId, membershipId, credentialVersion,
                purpose, Timestamp.from(verifiedAt), Timestamp.from(expiresAt)) == 1;
    }

    @Override
    public boolean consumeProof(byte[] proofDigest, long userId, long tenantId, long membershipId,
                                long credentialVersion, String purpose, Instant consumedAt) {
        requireTransaction();
        validate(proofDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        Objects.requireNonNull(consumedAt, "consumedAt must not be null");
        return jdbc.update("""
                UPDATE wms_tenant_mfa_step_up_proofs
                   SET consumed_at = ?
                 WHERE proof_digest = ?
                   AND user_id = ?
                   AND tenant_id = ?
                   AND membership_id = ?
                   AND credential_version = ?
                   AND purpose = ?
                   AND verified_at <= ?
                   AND expires_at > ?
                   AND consumed_at IS NULL
                   AND revoked_at IS NULL
                """, Timestamp.from(consumedAt), proofDigest.clone(), userId, tenantId, membershipId,
                credentialVersion, purpose, Timestamp.from(consumedAt), Timestamp.from(consumedAt)) == 1;
    }

    private static void validate(byte[] digest, long userId, long tenantId, long membershipId,
                                 long credentialVersion, String purpose) {
        Objects.requireNonNull(digest, "proofDigest must not be null");
        if (digest.length != 32 || userId < 1 || tenantId < 1 || membershipId < 1 || credentialVersion < 0
                || purpose == null || !ALLOWED_PURPOSES.contains(purpose)) {
            throw new IllegalArgumentException("Step-up proof binding is invalid");
        }
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Step-up proof storage requires the caller transaction");
        }
    }
}
