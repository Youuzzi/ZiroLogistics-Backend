package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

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
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlWmsTenantMfaStepUpProofStorageAdapterIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("wms_mfa_step_up_test")
            .withUsername("wms_mfa_step_up_test")
            .withPassword("wms_mfa_step_up_test");

    private static final SecureRandom RANDOM = new SecureRandom();
    private static DataSource dataSource;
    private static JdbcTemplate jdbc;
    private static TransactionTemplate transaction;
    private static MySqlWmsTenantMfaStepUpProofStorageAdapter adapter;

    @BeforeAll
    static void createSchema() throws Exception {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        adapter = new MySqlWmsTenantMfaStepUpProofStorageAdapter(jdbc);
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
                    CREATE TABLE wms_tenant_mfa_step_up_proofs (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        proof_digest BINARY(32) NOT NULL UNIQUE,
                        user_id BIGINT NOT NULL,
                        tenant_id BIGINT NOT NULL,
                        membership_id BIGINT NOT NULL,
                        credential_version BIGINT NOT NULL,
                        purpose VARCHAR(60) NOT NULL,
                        verified_at DATETIME(6) NOT NULL,
                        expires_at DATETIME(6) NOT NULL,
                        consumed_at DATETIME(6) NULL,
                        revoked_at DATETIME(6) NULL,
                        created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        CONSTRAINT fk_proof_user FOREIGN KEY (user_id) REFERENCES users(id),
                        CONSTRAINT fk_proof_tenant FOREIGN KEY (tenant_id) REFERENCES tenants(id),
                        CONSTRAINT fk_proof_membership FOREIGN KEY (membership_id, tenant_id, user_id)
                            REFERENCES tenant_memberships(id, tenant_id, user_id),
                        CONSTRAINT chk_proof_expiry CHECK (expires_at > verified_at),
                        CONSTRAINT chk_proof_terminal CHECK (consumed_at IS NULL OR revoked_at IS NULL)
                    ) ENGINE=InnoDB
                    """);
        }
    }

    @Test
    void storesAndConsumesProofOnlyForExactIdentityCredentialAndPurpose() {
        Identity id = identity();
        byte[] digest = digest();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.storeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 7,
                "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(120))));

        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 8,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(10))));
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 7,
                "MFA_FACTOR_RECOVERY", verified.plusSeconds(10))));
        assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.consumeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 7,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(10))));
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 7,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(11))));
    }

    @Test
    void rejectsForeignTenantMembershipBindingWithoutSideEffects() {
        Identity id = identity();
        Identity foreign = identity();
        byte[] digest = digest();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        assertThrows(RuntimeException.class, () -> transaction.execute(status -> adapter.storeProof(
                digest, id.userId(), foreign.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(60))));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM wms_tenant_mfa_step_up_proofs WHERE proof_digest = ?",
                Integer.class, digest));
    }

    @Test
    void expiredRevokedAndNotYetVerifiedProofsCannotBeConsumed() {
        Identity id = identity();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        byte[] expired = digest();
        byte[] revoked = digest();
        byte[] future = digest();
        transaction.execute(status -> {
            adapter.storeProof(expired, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(10));
            adapter.storeProof(revoked, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(60));
            adapter.storeProof(future, id.userId(), id.tenantId(), id.membershipId(), 1,
                    "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(20), verified.plusSeconds(60));
            jdbc.update("UPDATE wms_tenant_mfa_step_up_proofs SET revoked_at = ? WHERE proof_digest = ?",
                    java.sql.Timestamp.from(verified.plusSeconds(1)), revoked);
            return null;
        });
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                expired, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(11))));
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                revoked, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(2))));
        assertEquals(Boolean.FALSE, transaction.execute(status -> adapter.consumeProof(
                future, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(10))));
    }

    @Test
    void concurrentConsumptionHasExactlyOneWinner() throws Exception {
        Identity id = identity();
        byte[] digest = digest();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        transaction.execute(status -> adapter.storeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(120)));

        int workers = 8;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(10, java.util.concurrent.TimeUnit.SECONDS));
                    return transaction.execute(status -> adapter.consumeProof(
                            digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                            "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(20)));
                }));
            }
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            int winners = 0;
            for (Future<Boolean> future : futures) if (future.get(30, java.util.concurrent.TimeUnit.SECONDS)) winners++;
            assertEquals(1, winners);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void refusesToStoreOrConsumeOutsideCallerTransaction() {
        Identity id = identity();
        byte[] digest = digest();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        assertThrows(IllegalStateException.class, () -> adapter.storeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(60)));
        assertThrows(IllegalStateException.class, () -> adapter.consumeProof(
                digest, id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified.plusSeconds(1)));
    }

    @Test
    void rejectsInvalidDigestIdentityPurposeAndExpiry() {
        Identity id = identity();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(status -> adapter.storeProof(
                new byte[31], id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified, verified.plusSeconds(60))));
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(status -> adapter.storeProof(
                digest(), id.userId(), id.tenantId(), id.membershipId(), 1,
                "UNSUPPORTED_PURPOSE", verified, verified.plusSeconds(60))));
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(status -> adapter.storeProof(
                digest(), id.userId(), id.tenantId(), id.membershipId(), 1,
                "MFA_FACTOR_ENROLLMENT", verified, verified)));
    }

    @Test
    void acceptsEveryServerDefinedC1ActionPurpose() {
        Identity id = identity();
        Instant verified = Instant.parse("2026-11-29T10:00:00Z");
        for (var purpose : com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpPurpose.values()) {
            byte[] proof = digest();
            assertEquals(Boolean.TRUE, transaction.execute(status -> adapter.storeProof(
                    proof, id.userId(), id.tenantId(), id.membershipId(), 4,
                    purpose.name(), verified, verified.plusSeconds(120))));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM wms_tenant_mfa_step_up_proofs WHERE proof_digest = ? AND purpose = ?",
                    Integer.class, proof, purpose.name()));
        }
    }

    private static Identity identity() {
        String userPublicId = java.util.UUID.randomUUID().toString();
        String tenantPublicId = java.util.UUID.randomUUID().toString();
        jdbc.update("INSERT INTO users (public_id) VALUES (?)", userPublicId);
        jdbc.update("INSERT INTO tenants (public_id) VALUES (?)", tenantPublicId);
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id = ?", Long.class, userPublicId);
        long tenantId = jdbc.queryForObject("SELECT id FROM tenants WHERE public_id = ?", Long.class, tenantPublicId);
        jdbc.update("INSERT INTO tenant_memberships (tenant_id, user_id) VALUES (?, ?)", tenantId, userId);
        long membershipId = jdbc.queryForObject(
                "SELECT id FROM tenant_memberships WHERE tenant_id = ? AND user_id = ?", Long.class, tenantId, userId);
        return new Identity(userId, tenantId, membershipId);
    }

    private static byte[] digest() {
        byte[] value = new byte[32];
        RANDOM.nextBytes(value);
        return value;
    }

    private record Identity(long userId, long tenantId, long membershipId) { }
}
