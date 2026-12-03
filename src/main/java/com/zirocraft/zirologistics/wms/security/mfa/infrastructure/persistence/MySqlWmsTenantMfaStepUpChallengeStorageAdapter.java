package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpChallenge;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpChallengeStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpPurpose;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * MySQL persistence for tenant step-up challenges.
 *
 * The adapter stores an opaque public UUID reference and a digest for challenge lookup; it never
 * stores a raw challenge secret or TOTP code. Every operation is transaction-mandatory so challenge state,
 * TOTP replay watermark and proof issuance can commit or roll back together.
 */
public final class MySqlWmsTenantMfaStepUpChallengeStorageAdapter
        implements WmsTenantMfaStepUpChallengeStoragePort {

    private static final int MAX_ATTEMPTS = 10;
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

    public MySqlWmsTenantMfaStepUpChallengeStorageAdapter(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
    }

    @Override
    public boolean createChallenge(
            UUID publicId, byte[] challengeDigest, long userId, long tenantId, long membershipId,
            long credentialVersion, String purpose, Instant createdAt, Instant expiresAt) {
        requireTransaction();
        validateBinding(challengeDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        Objects.requireNonNull(publicId, "publicId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        if (!expiresAt.isAfter(createdAt) || expiresAt.isAfter(createdAt.plusSeconds(120))) {
            throw new IllegalArgumentException("Challenge expiry must be within two minutes");
        }
        return jdbc.update("""
                INSERT INTO wms_tenant_mfa_step_up_challenges
                    (public_id, challenge_digest, user_id, tenant_id, membership_id,
                     credential_version, purpose, expires_at, attempt_count, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
                """,
                publicId.toString(), challengeDigest.clone(), userId, tenantId, membershipId,
                credentialVersion, purpose, Timestamp.from(expiresAt), Timestamp.from(createdAt)) == 1;
    }

    @Override
    public Optional<WmsTenantMfaStepUpChallenge> findChallenge(
            byte[] challengeDigest, long userId, long tenantId, long membershipId,
            long credentialVersion, String purpose) {
        requireTransaction();
        validateBinding(challengeDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        return jdbc.query("""
                SELECT public_id, user_id, tenant_id, membership_id, credential_version,
                       purpose, created_at, expires_at, attempt_count, consumed_at, revoked_at
                FROM wms_tenant_mfa_step_up_challenges
                WHERE challenge_digest = ?
                  AND user_id = ?
                  AND tenant_id = ?
                  AND membership_id = ?
                  AND credential_version = ?
                  AND purpose = ?
                """, rs -> {
            if (!rs.next()) return Optional.empty();
            return Optional.of(new WmsTenantMfaStepUpChallenge(
                    UUID.fromString(rs.getString("public_id")),
                    rs.getLong("user_id"),
                    rs.getLong("tenant_id"),
                    rs.getLong("membership_id"),
                    rs.getLong("credential_version"),
                    rs.getString("purpose"),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("expires_at").toInstant(),
                    rs.getInt("attempt_count"),
                    instantOrNull(rs.getTimestamp("consumed_at")),
                    instantOrNull(rs.getTimestamp("revoked_at"))));
        }, challengeDigest.clone(), userId, tenantId, membershipId, credentialVersion, purpose);
    }

    @Override
    public boolean recordFailedAttempt(
            byte[] challengeDigest, long userId, long tenantId, long membershipId,
            long credentialVersion, String purpose, Instant attemptedAt) {
        requireTransaction();
        validateBinding(challengeDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        Objects.requireNonNull(attemptedAt, "attemptedAt must not be null");
        return jdbc.update("""
                UPDATE wms_tenant_mfa_step_up_challenges
                   SET attempt_count = attempt_count + 1
                 WHERE challenge_digest = ?
                   AND user_id = ?
                   AND tenant_id = ?
                   AND membership_id = ?
                   AND credential_version = ?
                   AND purpose = ?
                   AND created_at <= ?
                   AND expires_at > ?
                   AND attempt_count < ?
                   AND consumed_at IS NULL
                   AND revoked_at IS NULL
                """, challengeDigest.clone(), userId, tenantId, membershipId, credentialVersion, purpose,
                Timestamp.from(attemptedAt), Timestamp.from(attemptedAt), MAX_ATTEMPTS) == 1;
    }

    @Override
    public boolean consumeChallenge(
            byte[] challengeDigest, long userId, long tenantId, long membershipId,
            long credentialVersion, String purpose, Instant consumedAt) {
        requireTransaction();
        validateBinding(challengeDigest, userId, tenantId, membershipId, credentialVersion, purpose);
        Objects.requireNonNull(consumedAt, "consumedAt must not be null");
        return jdbc.update("""
                UPDATE wms_tenant_mfa_step_up_challenges
                   SET consumed_at = ?
                 WHERE challenge_digest = ?
                   AND user_id = ?
                   AND tenant_id = ?
                   AND membership_id = ?
                   AND credential_version = ?
                   AND purpose = ?
                   AND created_at <= ?
                   AND expires_at > ?
                   AND attempt_count < ?
                   AND consumed_at IS NULL
                   AND revoked_at IS NULL
                """, Timestamp.from(consumedAt), challengeDigest.clone(), userId, tenantId,
                membershipId, credentialVersion, purpose, Timestamp.from(consumedAt),
                Timestamp.from(consumedAt), MAX_ATTEMPTS) == 1;
    }

    private static void validateBinding(
            byte[] digest, long userId, long tenantId, long membershipId,
            long credentialVersion, String purpose) {
        validateDigest(digest);
        if (userId < 1 || tenantId < 1 || membershipId < 1 || credentialVersion < 0
                || purpose == null || !ALLOWED_PURPOSES.contains(purpose)) {
            throw new IllegalArgumentException("Step-up challenge binding is invalid");
        }
    }

    private static void validateDigest(byte[] digest) {
        Objects.requireNonNull(digest, "challengeDigest must not be null");
        if (digest.length != 32) {
            throw new IllegalArgumentException("Challenge digest must contain exactly 32 bytes");
        }
    }

    private static Instant instantOrNull(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Step-up challenge storage requires the caller transaction");
        }
    }
}
