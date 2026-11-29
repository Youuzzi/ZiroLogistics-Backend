package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRecoveryCodeHasher;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRecoveryCodeStoragePort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * MySQL implementation for tenant MFA recovery-code digest persistence.
 *
 * Plaintext recovery codes never cross this adapter boundary. Factor and user
 * rows are locked before replacing a set, while consumption is a single
 * conditional UPDATE so concurrent use of one code has exactly one winner.
 */
public final class MySqlWmsTenantMfaRecoveryCodeStorageAdapter
        implements WmsTenantMfaRecoveryCodeStoragePort {

    private static final String LOCK_ACTIVE_USER = """
            SELECT id FROM users
            WHERE public_id = ? AND status = 'ACTIVE'
            FOR UPDATE
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public MySqlWmsTenantMfaRecoveryCodeStorageAdapter(
            JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
        this.transaction = new TransactionTemplate(
                Objects.requireNonNull(transactionManager, "transactionManager must not be null"));
    }

    @Override
    public boolean replaceRecoveryCodes(
            String userPublicId,
            UUID factorPublicId,
            List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> codes,
            Instant createdAt) {
        requireCanonicalText(userPublicId, "userPublicId");
        Objects.requireNonNull(factorPublicId, "factorPublicId must not be null");
        Objects.requireNonNull(codes, "codes must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        if (codes.size() < 8 || codes.size() > 12) {
            throw new IllegalArgumentException("Recovery-code set must contain between 8 and 12 codes");
        }

        Set<String> uniqueDigests = new HashSet<>();
        for (WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest code : codes) {
            Objects.requireNonNull(code, "recovery-code digest must not be null");
            if (!uniqueDigests.add(code.keyVersion() + ":" + code.digestHex())) {
                throw new IllegalArgumentException("Recovery-code digests must be unique");
            }
        }

        return Boolean.TRUE.equals(transaction.execute(status -> {
            Long userId = jdbc.query(LOCK_ACTIVE_USER,
                    rs -> rs.next() ? rs.getLong(1) : null, userPublicId);
            if (userId == null) return false;

            Long factorId = jdbc.query("""
                    SELECT id FROM wms_tenant_mfa_factors
                    WHERE public_id = ?
                      AND user_id = ?
                      AND factor_type = 'TOTP'
                      AND status = 'ACTIVE'
                    FOR UPDATE
                    """, rs -> rs.next() ? rs.getLong(1) : null,
                    factorPublicId.toString(), userId);
            if (factorId == null) return false;

            jdbc.update("""
                    DELETE FROM wms_tenant_mfa_recovery_codes
                    WHERE factor_id = ? AND user_id = ?
                    """, factorId, userId);

            for (WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest code : codes) {
                jdbc.update("""
                        INSERT INTO wms_tenant_mfa_recovery_codes
                            (factor_id, user_id, code_digest, digest_key_version, created_at)
                        VALUES (?, ?, ?, ?, ?)
                        """, factorId, userId, code.digest(), code.keyVersion(),
                        Timestamp.from(createdAt));
            }
            return true;
        }));
    }

    @Override
    public boolean consumeRecoveryCode(
            String userPublicId,
            UUID factorPublicId,
            String digestKeyVersion,
            byte[] codeDigest,
            Instant consumedAt) {
        requireCanonicalText(userPublicId, "userPublicId");
        Objects.requireNonNull(factorPublicId, "factorPublicId must not be null");
        requireCanonicalText(digestKeyVersion, "digestKeyVersion");
        Objects.requireNonNull(codeDigest, "codeDigest must not be null");
        Objects.requireNonNull(consumedAt, "consumedAt must not be null");
        if (codeDigest.length != 32) {
            throw new IllegalArgumentException("Recovery-code digest must contain 32 bytes");
        }

        return jdbc.update("""
                UPDATE wms_tenant_mfa_recovery_codes recovery
                INNER JOIN users account
                    ON account.id = recovery.user_id
                   AND account.status = 'ACTIVE'
                INNER JOIN wms_tenant_mfa_factors factor
                    ON factor.id = recovery.factor_id
                   AND factor.user_id = recovery.user_id
                   AND factor.status = 'ACTIVE'
                   AND factor.factor_type = 'TOTP'
                SET recovery.consumed_at = ?
                WHERE account.public_id = ?
                  AND factor.public_id = ?
                  AND recovery.digest_key_version = ?
                  AND recovery.code_digest = ?
                  AND recovery.consumed_at IS NULL
                """, Timestamp.from(consumedAt), userPublicId, factorPublicId.toString(),
                digestKeyVersion, codeDigest.clone()) == 1;
    }

    private static void requireCanonicalText(String value, String name) {
        if (value == null || value.isBlank() || !value.equals(value.strip())) {
            throw new IllegalArgumentException(name + " must be canonical and non-blank");
        }
    }
}
