package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaFactorLifecyclePort;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlWmsTenantMfaFactorLifecycleAdapterIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("wms_tenant_mfa_factor_lifecycle_test")
            .withUsername("wms_mfa_factor_user")
            .withPassword("wms_tenant_mfa_factor_lifecycle_test");

    private static JdbcTemplate jdbc;
    private static WmsTenantMfaFactorLifecyclePort adapter;

    @BeforeAll
    static void createSchema() {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/wms-migration")
                .target("31")
                .load()
                .migrate();
        DataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        adapter = new MySqlWmsTenantMfaFactorLifecycleAdapter(
                jdbc, new DataSourceTransactionManager(dataSource));
    }

    @Test
    void activatesOnlyPendingFactorAndSeedsReplayWatermarkWithEnrollmentCodeStep() {
        String user = insertUser("ACTIVE");
        UUID factor = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T09:00:00Z");
        byte[] nonce = new byte[12];
        byte[] encryptedSeed = new byte[36];
        java.util.Arrays.fill(nonce, (byte) 7);
        java.util.Arrays.fill(encryptedSeed, (byte) 9);
        long id = adapter.createPendingFactor(user, factor, "v1",
                nonce, encryptedSeed, now, now.plusSeconds(600));

        assertEquals("PENDING", status(id));
        var pending = adapter.findPendingFactor(user, factor, now.plusSeconds(1)).orElseThrow();
        assertEquals(id, pending.factorId());
        assertEquals(factor, pending.factorPublicId());
        assertEquals("v1", pending.encryptionKeyVersion());
        assertArrayEquals(nonce, pending.nonce());
        assertArrayEquals(encryptedSeed, pending.encryptedSeed());
        assertEquals(now.plusSeconds(600), pending.expiresAt());
        assertTrue(adapter.findPendingFactor(user, factor, now.plusSeconds(600)).isEmpty());

        assertTrue(adapter.activatePendingFactor(user, factor, 1234, now.plusSeconds(30)));
        assertTrue(adapter.findPendingFactor(user, factor, now.plusSeconds(31)).isEmpty());
        assertEquals("ACTIVE", status(id));
        assertEquals(1234L, jdbc.queryForObject(
                "SELECT last_accepted_time_step FROM wms_tenant_mfa_factors WHERE id = ?",
                Long.class, id));
        assertFalse(adapter.activatePendingFactor(user, factor, 1235, now.plusSeconds(31)));
    }

    @Test
    void reenrollmentRetiresExpiredPendingFactorAndErasesItsEncryptedSeed() {
        String user = insertUser("ACTIVE");
        UUID expiredFactor = UUID.randomUUID();
        UUID replacementFactor = UUID.randomUUID();
        Instant startedAt = Instant.parse("2026-11-27T09:00:00Z");
        long expiredId = adapter.createPendingFactor(user, expiredFactor, "v1",
                new byte[12], new byte[36], startedAt, startedAt.plusSeconds(300));

        Instant retryAt = startedAt.plusSeconds(301);
        long replacementId = adapter.createPendingFactor(user, replacementFactor, "v1",
                new byte[12], new byte[36], retryAt, retryAt.plusSeconds(300));

        assertEquals("REVOKED", status(expiredId));
        assertNull(jdbc.queryForObject(
                "SELECT encrypted_seed FROM wms_tenant_mfa_factors WHERE id = ?",
                byte[].class, expiredId));
        assertNull(jdbc.queryForObject(
                "SELECT seed_nonce FROM wms_tenant_mfa_factors WHERE id = ?",
                byte[].class, expiredId));
        assertEquals(retryAt, jdbc.queryForObject(
                "SELECT revoked_at FROM wms_tenant_mfa_factors WHERE id = ?",
                java.sql.Timestamp.class, expiredId).toInstant());
        assertEquals("PENDING", status(replacementId));
        assertTrue(adapter.findPendingFactor(user, expiredFactor, retryAt).isEmpty());
        assertTrue(adapter.findPendingFactor(user, replacementFactor, retryAt).isPresent());
    }

    @Test
    void rejectsExpiredPendingFactorAndInactiveUser() {
        String user = insertUser("ACTIVE");
        UUID expired = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T09:00:00Z");
        long id = adapter.createPendingFactor(user, expired, "v1",
                new byte[12], new byte[36], now.minusSeconds(700), now.minusSeconds(100));
        assertFalse(adapter.activatePendingFactor(user, expired, 100, now));
        assertEquals("PENDING", status(id));

        String inactive = insertUser("SUSPENDED");
        assertThrows(IllegalStateException.class, () -> adapter.createPendingFactor(
                inactive, UUID.randomUUID(), "v1", new byte[12], new byte[36],
                now, now.plusSeconds(300)));
    }

    @Test
    void enforcesOneNonRevokedFactorPerUserAndErasesCiphertextOnRevocation() {
        String user = insertUser("ACTIVE");
        UUID factor = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T09:00:00Z");
        long id = adapter.createPendingFactor(user, factor, "v1",
                new byte[12], new byte[36], now, now.plusSeconds(300));
        assertThrows(IllegalStateException.class, () -> adapter.createPendingFactor(
                user, UUID.randomUUID(), "v1", new byte[12], new byte[36],
                now, now.plusSeconds(300)));

        assertTrue(adapter.revokeFactor(user, factor, now.plusSeconds(1)));
        assertEquals("REVOKED", status(id));
        assertNull(jdbc.queryForObject(
                "SELECT encrypted_seed FROM wms_tenant_mfa_factors WHERE id = ?",
                byte[].class, id));
        assertFalse(adapter.revokeFactor(user, factor, now.plusSeconds(2)));
    }

    @Test
    void rejectsInvalidExpiryAndMalformedCiphertextBeforePersistence() {
        String user = insertUser("ACTIVE");
        Instant now = Instant.parse("2026-11-27T09:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> adapter.createPendingFactor(
                user, UUID.randomUUID(), "v1", new byte[11], new byte[36], now, now.plusSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> adapter.createPendingFactor(
                user, UUID.randomUUID(), "v1", new byte[12], new byte[36], now, now.plusSeconds(601)));
    }

    @Test
    void concurrentEnrollmentConfirmationAllowsOnlyOneActivation() throws Exception {
        String user = insertUser("ACTIVE");
        UUID factor = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-27T09:00:00Z");
        long id = adapter.createPendingFactor(user, factor, "v1",
                new byte[12], new byte[36], now, now.plusSeconds(300));
        var start = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return adapter.activatePendingFactor(user, factor, 1234, now.plusSeconds(30));
            });
            var second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return adapter.activatePendingFactor(user, factor, 1234, now.plusSeconds(30));
            });

            boolean firstActivated = first.get(10, TimeUnit.SECONDS);
            boolean secondActivated = second.get(10, TimeUnit.SECONDS);

            assertNotEquals(firstActivated, secondActivated,
                    "Exactly one concurrent confirmation may transition PENDING to ACTIVE");
            assertEquals("ACTIVE", status(id));
            assertEquals(1234L, jdbc.queryForObject(
                    "SELECT last_accepted_time_step FROM wms_tenant_mfa_factors WHERE id = ?",
                    Long.class, id));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static String insertUser(String status) {
        String publicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO users (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, 'test-only-hash', 'MFA Lifecycle Test User', ?)
                """, publicId, publicId + "@example.test", status);
        return publicId;
    }

    private static String status(long id) {
        return jdbc.queryForObject(
                "SELECT status FROM wms_tenant_mfa_factors WHERE id = ?",
                String.class, id);
    }
}
