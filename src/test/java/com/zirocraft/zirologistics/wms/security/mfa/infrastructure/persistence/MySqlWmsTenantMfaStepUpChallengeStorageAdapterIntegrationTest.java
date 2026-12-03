package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpChallenge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlWmsTenantMfaStepUpChallengeStorageAdapterIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("wms_mfa_challenge_test")
            .withUsername("wms_mfa_challenge_test")
            .withPassword("wms_mfa_challenge_test");

    private static DataSource dataSource;
    private static JdbcTemplate jdbc;
    private static TransactionTemplate transaction;
    private static MySqlWmsTenantMfaStepUpChallengeStorageAdapter adapter;

    @BeforeAll
    static void createSchema() throws Exception {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        adapter = new MySqlWmsTenantMfaStepUpChallengeStorageAdapter(jdbc);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE users (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        public_id CHAR(36) NOT NULL UNIQUE
                    ) ENGINE=InnoDB
                    """);
            statement.execute("""
                    CREATE TABLE tenants (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        public_id CHAR(36) NOT NULL UNIQUE
                    ) ENGINE=InnoDB
                    """);
            statement.execute("""
                    CREATE TABLE tenant_memberships (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        tenant_id BIGINT NOT NULL,
                        user_id BIGINT NOT NULL,
                        UNIQUE KEY uk_membership_scope (id, tenant_id, user_id),
                        CONSTRAINT fk_membership_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
                        CONSTRAINT fk_membership_user FOREIGN KEY (user_id) REFERENCES users(id)
                    ) ENGINE=InnoDB
                    """);
            statement.execute("""
                    CREATE TABLE wms_tenant_mfa_step_up_challenges (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        public_id CHAR(36) NOT NULL UNIQUE,
                        challenge_digest BINARY(32) NOT NULL UNIQUE,
                        user_id BIGINT NOT NULL,
                        tenant_id BIGINT NOT NULL,
                        membership_id BIGINT NOT NULL,
                        credential_version BIGINT NOT NULL,
                        purpose VARCHAR(60) NOT NULL,
                        expires_at DATETIME(6) NOT NULL,
                        attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
                        consumed_at DATETIME(6) NULL,
                        revoked_at DATETIME(6) NULL,
                        created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        CONSTRAINT fk_challenge_user FOREIGN KEY (user_id) REFERENCES users(id),
                        CONSTRAINT fk_challenge_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
                        CONSTRAINT fk_challenge_membership FOREIGN KEY (membership_id, tenant_id, user_id)
                            REFERENCES tenant_memberships(id, tenant_id, user_id),
                        CONSTRAINT chk_challenge_expiry CHECK (expires_at > created_at),
                        CONSTRAINT chk_challenge_attempts CHECK (attempt_count <= 10),
                        CONSTRAINT chk_challenge_terminal CHECK (consumed_at IS NULL OR revoked_at IS NULL)
                    ) ENGINE=InnoDB
                    """);
        }
    }

    @Test
    void storesOnlyDigestAndReturnsExactPersistedChallengeBinding() {
        Identity id = identity();
        UUID publicId = UUID.randomUUID();
        byte[] digest = digest("challenge-a");
        Instant created = Instant.parse("2026-12-03T10:00:00Z");
        Instant expiry = created.plusSeconds(120);

        assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.createChallenge(
                publicId, digest, id.userId(), id.tenantId(), id.membershipId(), 9,
                "WMS_OUTBOUND_SHIPMENT_ALLOCATE", created, expiry)));

        WmsTenantMfaStepUpChallenge stored = transaction.execute(status ->
                adapter.findChallenge(digest, id.userId(), id.tenantId(), id.membershipId(), 9,
                        "WMS_OUTBOUND_SHIPMENT_ALLOCATE").orElseThrow());
        assertEquals(publicId, stored.publicId());
        assertEquals(id.userId(), stored.userId());
        assertEquals(id.tenantId(), stored.tenantId());
        assertEquals(id.membershipId(), stored.membershipId());
        assertEquals(9L, stored.credentialVersion());
        assertEquals("WMS_OUTBOUND_SHIPMENT_ALLOCATE", stored.purpose());
        assertEquals(created, stored.createdAt());
        assertEquals(expiry, stored.expiresAt());
        assertEquals(0, stored.attemptCount());
        assertNull(stored.consumedAt());
        assertNull(stored.revokedAt());
        assertFalse(stored.toString().contains(java.util.HexFormat.of().formatHex(digest)));
    }

    @Test
    void consumptionRequiresExactUserTenantMembershipCredentialAndPurposeAndIsOneTime() {
        Identity id = identity();
        Identity foreign = identity();
        byte[] digest = digest("challenge-binding");
        Instant created = Instant.parse("2026-12-03T10:00:00Z");
        Instant consumed = created.plusSeconds(10);
        transaction.execute(status -> adapter.createChallenge(
                UUID.randomUUID(), digest, id.userId(), id.tenantId(), id.membershipId(), 4,
                "WMS_PICKING_CONFIRM", created, created.plusSeconds(120)));

        assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.findChallenge(
                digest, id.userId(), id.tenantId(), id.membershipId(), 4, "WMS_PICKING_CONFIRM").isPresent()));
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.findChallenge(
                digest, id.userId(), foreign.tenantId(), id.membershipId(), 4, "WMS_PICKING_CONFIRM").isPresent()));
        assertFalse(consume(digest, id, id.tenantId(), id.membershipId(), 5, "WMS_PICKING_CONFIRM", consumed));
        assertFalse(consume(digest, id, foreign.tenantId(), id.membershipId(), 4, "WMS_PICKING_CONFIRM", consumed));
        assertFalse(consume(digest, id, id.tenantId(), foreign.membershipId(), 4, "WMS_PICKING_CONFIRM", consumed));
        assertFalse(consume(digest, id, id.tenantId(), id.membershipId(), 4, "WMS_PUTAWAY_CONFIRM", consumed));
        assertTrue(consume(digest, id, id.tenantId(), id.membershipId(), 4, "WMS_PICKING_CONFIRM", consumed));
        assertFalse(consume(digest, id, id.tenantId(), id.membershipId(), 4, "WMS_PICKING_CONFIRM", consumed.plusSeconds(1)));
    }

    @Test
    void expiredAndNotYetCreatedChallengesCannotBeConsumed() {
        Identity id = identity();
        Instant created = Instant.parse("2026-12-03T10:00:00Z");
        byte[] expired = digest("challenge-expired");
        byte[] future = digest("challenge-future");
        transaction.execute(status -> {
            adapter.createChallenge(UUID.randomUUID(), expired, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "WMS_PUTAWAY_CONFIRM", created, created.plusSeconds(5));
            adapter.createChallenge(UUID.randomUUID(), future, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "WMS_PUTAWAY_CONFIRM", created.plusSeconds(20), created.plusSeconds(60));
            return null;
        });

        assertFalse(consume(expired, id, id.tenantId(), id.membershipId(), 1,
                "WMS_PUTAWAY_CONFIRM", created.plusSeconds(5)));
        assertFalse(consume(future, id, id.tenantId(), id.membershipId(), 1,
                "WMS_PUTAWAY_CONFIRM", created.plusSeconds(10)));
    }

    @Test
    void failedAttemptsAreDurableAndChallengeLocksAtTenAttempts() {
        Identity id = identity();
        byte[] digest = digest("challenge-attempts");
        Instant created = Instant.parse("2026-12-03T10:00:00Z");
        transaction.execute(status -> adapter.createChallenge(
                UUID.randomUUID(), digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "WMS_REPLENISHMENT_TASK_CONFIRM", created, created.plusSeconds(120)));

        for (int attempt = 1; attempt <= 10; attempt++) {
            Instant attemptedAt = created.plusSeconds(attempt);
            assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.recordFailedAttempt(digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "WMS_REPLENISHMENT_TASK_CONFIRM", attemptedAt)));
        }
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.recordFailedAttempt(
                digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "WMS_REPLENISHMENT_TASK_CONFIRM", created.plusSeconds(11))));
        WmsTenantMfaStepUpChallenge stored = transaction.execute(status ->
                adapter.findChallenge(digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                        "WMS_REPLENISHMENT_TASK_CONFIRM").orElseThrow());
        assertEquals(10, stored.attemptCount());
        assertFalse(consume(digest, id, id.tenantId(), id.membershipId(), 1,
                "WMS_REPLENISHMENT_TASK_CONFIRM", created.plusSeconds(20)));
    }

    @Test
    void challengeCreationRollsBackWithTheCallerTransaction() {
        Identity id = identity();
        byte[] digest = digest("challenge-rollback");
        Instant created = Instant.parse("2026-12-03T10:00:00Z");

        assertThrows(IllegalStateException.class, () -> transaction.execute(status -> {
            adapter.createChallenge(UUID.randomUUID(), digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "WMS_INVENTORY_POST", created, created.plusSeconds(60));
            throw new IllegalStateException("force rollback");
        }));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM wms_tenant_mfa_step_up_challenges WHERE challenge_digest = ?",
                Integer.class, digest));
    }

    @Test
    void allStorageOperationsRequireAnExistingCallerTransaction() {
        Identity id = identity();
        byte[] digest = digest("challenge-no-tx");
        Instant created = Instant.parse("2026-12-03T10:00:00Z");

        assertThrows(IllegalStateException.class, () -> adapter.createChallenge(
                UUID.randomUUID(), digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "WMS_INVENTORY_POST", created, created.plusSeconds(60)));
        assertThrows(IllegalStateException.class, () -> adapter.findChallenge(digest, id.userId(), id.tenantId(), id.membershipId(), 1, "WMS_INVENTORY_POST"));
        assertThrows(IllegalStateException.class, () -> adapter.recordFailedAttempt(digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "WMS_INVENTORY_POST", created));
        assertThrows(IllegalStateException.class, () -> adapter.consumeChallenge(
                digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "WMS_INVENTORY_POST", created.plusSeconds(1)));
    }

    private boolean consume(
            byte[] digest, Identity id, long tenantId, long membershipId,
            long credentialVersion, String purpose, Instant at) {
        return transaction.execute(status -> adapter.consumeChallenge(
                digest, id.userId(), tenantId, membershipId, credentialVersion, purpose, at));
    }

    private Identity identity() {
        String userPublicId = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO users (public_id) VALUES (?)", userPublicId);
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id=?", Long.class, userPublicId);

        String tenantPublicId = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO tenants (public_id) VALUES (?)", tenantPublicId);
        long tenantId = jdbc.queryForObject("SELECT id FROM tenants WHERE public_id=?", Long.class, tenantPublicId);

        jdbc.update("INSERT INTO tenant_memberships (tenant_id, user_id) VALUES (?, ?)", tenantId, userId);
        long membershipId = jdbc.queryForObject(
                "SELECT id FROM tenant_memberships WHERE tenant_id=? AND user_id=?",
                Long.class, tenantId, userId);
        return new Identity(userId, tenantId, membershipId);
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private record Identity(long userId, long tenantId, long membershipId) {}
}
