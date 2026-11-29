package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRecoveryCodeHasher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlWmsTenantMfaRecoveryCodeStorageAdapterIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("wms_mfa_recovery_test")
            .withUsername("wms_mfa_recovery_test")
            .withPassword("wms_mfa_recovery_test");

    private static JdbcTemplate jdbc;
    private static DataSource dataSource;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @BeforeAll
    static void createDisposableSchema() throws Exception {
        dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE users (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        public_id CHAR(36) NOT NULL UNIQUE,
                        status VARCHAR(20) NOT NULL
                    ) ENGINE=InnoDB
                    """);
            statement.execute("""
                    CREATE TABLE wms_tenant_mfa_factors (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        public_id CHAR(36) NOT NULL UNIQUE,
                        user_id BIGINT NOT NULL,
                        factor_type VARCHAR(20) NOT NULL,
                        status VARCHAR(20) NOT NULL,
                        UNIQUE KEY uk_test_factor_identity (id, user_id),
                        CONSTRAINT fk_recovery_factor_user
                            FOREIGN KEY (user_id) REFERENCES users(id)
                    ) ENGINE=InnoDB
                    """);
            statement.execute("""
                    CREATE TABLE wms_tenant_mfa_recovery_codes (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        factor_id BIGINT NOT NULL,
                        user_id BIGINT NOT NULL,
                        code_digest BINARY(32) NOT NULL UNIQUE,
                        digest_key_version VARCHAR(64) NOT NULL,
                        created_at DATETIME(6) NOT NULL,
                        consumed_at DATETIME(6) NULL,
                        KEY idx_recovery_factor (factor_id, user_id, consumed_at),
                        CONSTRAINT fk_recovery_factor
                            FOREIGN KEY (factor_id, user_id)
                            REFERENCES wms_tenant_mfa_factors(id, user_id)
                    ) ENGINE=InnoDB
                    """);
        }
    }

    private MySqlWmsTenantMfaRecoveryCodeStorageAdapter adapter() {
        return new MySqlWmsTenantMfaRecoveryCodeStorageAdapter(
                new JdbcTemplate(dataSource), new DataSourceTransactionManager(dataSource));
    }

    @Test
    void replacesCodesAtomicallyAndOnlyForAnActiveOwnedFactor() {
        Identity identity = identity("ACTIVE", "ACTIVE");
        List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> first = digests(8, 1);
        assertTrue(adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), first, Instant.parse("2026-11-29T00:00:00Z")));
        assertEquals(8, countCodes(identity.factorId()));

        List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> replacement = digests(10, 30);
        assertTrue(adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), replacement, Instant.parse("2026-11-29T00:01:00Z")));
        assertEquals(10, countCodes(identity.factorId()));
        assertEquals(10, jdbc.queryForObject("""
                SELECT COUNT(*) FROM wms_tenant_mfa_recovery_codes
                WHERE factor_id = ? AND consumed_at IS NULL
                """, Integer.class, identity.factorId()));

        Identity inactive = identity("ACTIVE", "REVOKED");
        assertFalse(adapter().replaceRecoveryCodes(
                inactive.userPublicId(), inactive.factorPublicId(), digests(8, 60), Instant.now()));
        assertEquals(0, countCodes(inactive.factorId()));
    }

    @Test
    void consumesMatchingDigestOnlyOnceAndRejectsWrongIdentityOrFactor() {
        Identity identity = identity("ACTIVE", "ACTIVE");
        Identity other = identity("ACTIVE", "ACTIVE");
        var code = digests(8, 90).getFirst();
        assertTrue(adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), digestsWith(code), Instant.now()));

        assertFalse(adapter().consumeRecoveryCode(
                other.userPublicId(), identity.factorPublicId(), code.keyVersion(), code.digest(), Instant.now()));
        assertFalse(adapter().consumeRecoveryCode(
                identity.userPublicId(), other.factorPublicId(), code.keyVersion(), code.digest(), Instant.now()));
        assertTrue(adapter().consumeRecoveryCode(
                identity.userPublicId(), identity.factorPublicId(), code.keyVersion(), code.digest(), Instant.now()));
        assertFalse(adapter().consumeRecoveryCode(
                identity.userPublicId(), identity.factorPublicId(), code.keyVersion(), code.digest(), Instant.now()));
        assertNotNull(jdbc.queryForObject("""
                SELECT consumed_at FROM wms_tenant_mfa_recovery_codes
                WHERE factor_id = ? AND code_digest = ?
                """, java.sql.Timestamp.class, identity.factorId(), code.digest()));
    }

    @Test
    void concurrentConsumptionOfOneCodeHasExactlyOneWinner() throws Exception {
        Identity identity = identity("ACTIVE", "ACTIVE");
        var code = digests(8, 120).getFirst();
        assertTrue(adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), digestsWith(code), Instant.now()));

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
                    return adapter().consumeRecoveryCode(identity.userPublicId(), identity.factorPublicId(),
                            code.keyVersion(), code.digest(), Instant.now());
                }));
            }
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            int winners = 0;
            for (Future<Boolean> future : futures) {
                if (future.get(30, java.util.concurrent.TimeUnit.SECONDS)) winners++;
            }
            assertEquals(1, winners);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsInactiveAccountsAndInvalidRecoverySets() {
        Identity inactive = identity("SUSPENDED", "ACTIVE");
        assertFalse(adapter().replaceRecoveryCodes(
                inactive.userPublicId(), inactive.factorPublicId(), digests(8, 150), Instant.now()));

        Identity identity = identity("ACTIVE", "ACTIVE");
        assertThrows(IllegalArgumentException.class, () -> adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), digests(7, 180), Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> adapter().replaceRecoveryCodes(
                identity.userPublicId(), identity.factorPublicId(), List.of(), Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> adapter().consumeRecoveryCode(
                identity.userPublicId(), identity.factorPublicId(), "v1", new byte[31], Instant.now()));
        assertThrows(IllegalArgumentException.class, () -> adapter().consumeRecoveryCode(
                " " + identity.userPublicId(), identity.factorPublicId(), "v1", new byte[32], Instant.now()));
    }

    private static Identity identity(String userStatus, String factorStatus) {
        String userPublicId = UUID.randomUUID().toString();
        UUID factorPublicId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (public_id, status) VALUES (?, ?)", userPublicId, userStatus);
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id = ?", Long.class, userPublicId);
        jdbc.update("""
                INSERT INTO wms_tenant_mfa_factors (public_id, user_id, factor_type, status)
                VALUES (?, ?, 'TOTP', ?)
                """, factorPublicId.toString(), userId, factorStatus);
        Long factorId = jdbc.queryForObject(
                "SELECT id FROM wms_tenant_mfa_factors WHERE public_id = ?", Long.class, factorPublicId.toString());
        return new Identity(userPublicId, factorPublicId, userId, factorId);
    }

    private static List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> digests(int count, int offset) {
        List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            byte[] digest = new byte[32];
            SECURE_RANDOM.nextBytes(digest);
            result.add(new WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest("v1", digest));
        }
        return result;
    }

    private static List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> digestsWith(
            WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest first) {
        List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> result = new ArrayList<>();
        result.add(first);
        result.addAll(digests(7, 220));
        return result;
    }

    private static int countCodes(long factorId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM wms_tenant_mfa_recovery_codes WHERE factor_id = ?",
                Integer.class, factorId);
    }

    private record Identity(String userPublicId, UUID factorPublicId, long userId, long factorId) {
    }
}
