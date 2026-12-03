package com.zirocraft.zirologistics.wms.platform.identity.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformCredentialAuthenticationException;
import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottleKeyHasher;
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
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlPlatformLoginThrottleAdapterIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("platform_login_throttle_test")
            .withUsername("platform_login_throttle_test")
            .withPassword("platform_login_throttle_test");

    private static DataSource dataSource;
    private static JdbcTemplate jdbc;
    private static MySqlPlatformLoginThrottleAdapter adapter;
    private static PlatformLoginThrottleKeyHasher hasher;

    @BeforeAll
    static void createSchema() throws Exception {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        hasher = new PlatformLoginThrottleKeyHasher(2, new byte[32]);
        adapter = new MySqlPlatformLoginThrottleAdapter(
                jdbc, new DataSourceTransactionManager(dataSource), hasher,
                Duration.ofMinutes(1), 100, Duration.ofMinutes(10), 2,
                Duration.ofMinutes(5), Clock.fixed(NOW, ZoneOffset.UTC));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE platform_login_throttle_buckets (
                        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                        bucket_type VARCHAR(16) NOT NULL,
                        key_version SMALLINT UNSIGNED NOT NULL,
                        bucket_key_hash BINARY(32) NOT NULL,
                        window_started_at DATETIME(6) NOT NULL,
                        attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
                        blocked_until DATETIME(6) NULL,
                        created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
                            ON UPDATE CURRENT_TIMESTAMP(6),
                        UNIQUE KEY uk_bucket_window (bucket_type, key_version, bucket_key_hash, window_started_at),
                        KEY idx_account_cooldown (bucket_type, key_version, bucket_key_hash, blocked_until),
                        CONSTRAINT chk_bucket_type CHECK (bucket_type IN ('ACCOUNT', 'SOURCE')),
                        CONSTRAINT chk_key_version CHECK (key_version > 0),
                        CONSTRAINT chk_source_not_blocked CHECK (bucket_type = 'ACCOUNT' OR blocked_until IS NULL)
                    ) ENGINE=InnoDB
                    """);
        }
    }

    @Test
    void sourceWindowAdmitsConfiguredMaximumAndRejectsTheNextRequest() {
        MySqlPlatformLoginThrottleAdapter limited = new MySqlPlatformLoginThrottleAdapter(
                jdbc, new DataSourceTransactionManager(dataSource), hasher,
                Duration.ofMinutes(1), 2, Duration.ofMinutes(10), 5,
                Duration.ofMinutes(5), Clock.fixed(NOW, ZoneOffset.UTC));

        limited.recordSuccessfulCredential(limited.beginAttempt("ops@example.test", "192.0.2.20"));
        limited.recordSuccessfulCredential(limited.beginAttempt("ops@example.test", "192.0.2.20"));

        assertThrows(PlatformCredentialAuthenticationException.class,
                () -> limited.beginAttempt("ops@example.test", "192.0.2.20"));
    }

    @Test
    void repeatedCredentialFailuresActivateAccountCooldownAndSuccessfulCredentialResetsIt() {
        adapter.recordFailedCredential(adapter.beginAttempt("cooldown@example.test", "192.0.2.21"));
        adapter.recordFailedCredential(adapter.beginAttempt("cooldown@example.test", "192.0.2.21"));

        assertThrows(PlatformCredentialAuthenticationException.class,
                () -> adapter.beginAttempt("cooldown@example.test", "192.0.2.22"));

        MySqlPlatformLoginThrottleAdapter afterCooldown = new MySqlPlatformLoginThrottleAdapter(
                jdbc, new DataSourceTransactionManager(dataSource), hasher,
                Duration.ofMinutes(1), 100, Duration.ofMinutes(10), 2,
                Duration.ofMinutes(5), Clock.fixed(NOW.plus(Duration.ofMinutes(6)), ZoneOffset.UTC));
        afterCooldown.recordSuccessfulCredential(
                afterCooldown.beginAttempt("cooldown@example.test", "192.0.2.23"));

        assertDoesNotThrow(() -> afterCooldown.beginAttempt("cooldown@example.test", "192.0.2.24"));
        assertEquals(0, accountBucketCount("cooldown@example.test"));
    }

    @Test
    void successfulAuthenticationResetsOnlyAccountBucketsAndPreservesSourceHistory() {
        String email = "source-preserved@example.test";
        String address = "192.0.2.30";
        adapter.recordFailedCredential(adapter.beginAttempt(email, address));
        adapter.recordSuccessfulCredential(adapter.beginAttempt(email, address));

        assertEquals(0, accountBucketCount(email));
        PlatformLoginThrottleKeyHasher.BucketKey source = hasher.hashSourceAddress(address);
        Integer sourceAttempts = jdbc.queryForObject("""
                SELECT SUM(attempt_count) FROM platform_login_throttle_buckets
                WHERE bucket_type = 'SOURCE' AND key_version = ? AND bucket_key_hash = ?
                """, Integer.class, source.keyVersion(), source.digest());
        assertEquals(2, sourceAttempts);
    }

    @Test
    void concurrentFailureUpdatesDoNotLoseAccountAttempts() throws Exception {
        String email = "parallel@example.test";
        String address = "192.0.2.40";
        int workers = 8;
        List<PlatformLoginThrottlePortAttempt> attempts = new ArrayList<>();
        for (int i = 0; i < workers; i++) {
            attempts.add(new PlatformLoginThrottlePortAttempt(
                    adapter.beginAttempt(email, address)));
        }

        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (PlatformLoginThrottlePortAttempt attempt : attempts) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(10, java.util.concurrent.TimeUnit.SECONDS));
                    adapter.recordFailedCredential(attempt.value());
                    return null;
                }));
            }
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> future : futures) future.get();

            PlatformLoginThrottleKeyHasher.BucketKey account = hasher.hashAccountEmail(email);
            Integer count = jdbc.queryForObject("""
                    SELECT SUM(attempt_count) FROM platform_login_throttle_buckets
                    WHERE bucket_type = 'ACCOUNT' AND key_version = ? AND bucket_key_hash = ?
                    """, Integer.class, account.keyVersion(), account.digest());
            assertEquals(workers, count);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void databaseStoresOnlyFixedLengthDigestsNotEmailOrSourceAddress() {
        String email = "private-operator@example.test";
        String address = "192.0.2.55";
        adapter.recordSuccessfulCredential(adapter.beginAttempt(email, address));

        PlatformLoginThrottleKeyHasher.BucketKey account = hasher.hashAccountEmail(email);
        Integer rows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM platform_login_throttle_buckets
                WHERE bucket_type = 'SOURCE' AND key_version = ? AND OCTET_LENGTH(bucket_key_hash) = 32
                """, Integer.class, account.keyVersion());
        assertTrue(rows >= 1);
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM platform_login_throttle_buckets
                WHERE CAST(bucket_key_hash AS CHAR) LIKE CONCAT('%', ?, '%')
                """, Integer.class, email));
    }

    private Integer accountBucketCount(String email) {
        PlatformLoginThrottleKeyHasher.BucketKey key = hasher.hashAccountEmail(email);
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM platform_login_throttle_buckets
                WHERE bucket_type = 'ACCOUNT' AND key_version = ? AND bucket_key_hash = ?
                """, Integer.class, key.keyVersion(), key.digest());
    }

    private record PlatformLoginThrottlePortAttempt(
            com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottlePort.Attempt value) {}
}
