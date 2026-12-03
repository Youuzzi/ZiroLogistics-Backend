package com.zirocraft.zirologistics.wms.platform.identity.infrastructure.persistence;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformCredentialAuthenticationException;
import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottleKeyHasher;
import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottlePort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Isolated MySQL implementation of platform operator login throttling.
 * It never reuses tenant throttle tables, keys, or identifiers.
 */
public final class MySqlPlatformLoginThrottleAdapter implements PlatformLoginThrottlePort {
    private static final String UPSERT_SOURCE = """
            INSERT INTO platform_login_throttle_buckets
                (bucket_type, key_version, bucket_key_hash, window_started_at, attempt_count)
            VALUES ('SOURCE', ?, ?, ?, 1)
            ON DUPLICATE KEY UPDATE attempt_count = attempt_count + 1
            """;
    private static final String UPSERT_ACCOUNT_FAILURE = """
            INSERT INTO platform_login_throttle_buckets
                (bucket_type, key_version, bucket_key_hash, window_started_at, attempt_count, blocked_until)
            VALUES ('ACCOUNT', ?, ?, ?, 1, CASE WHEN ? <= 1 THEN ? ELSE NULL END)
            ON DUPLICATE KEY UPDATE
                blocked_until = CASE
                    WHEN attempt_count + 1 >= ? THEN ?
                    ELSE blocked_until
                END,
                attempt_count = attempt_count + 1
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final PlatformLoginThrottleKeyHasher hasher;
    private final Duration sourceWindow;
    private final int sourceMaximumRequests;
    private final Duration accountFailureWindow;
    private final int accountFailureThreshold;
    private final Duration accountCooldown;
    private final Clock clock;
    private final Object attemptOwner = new Object();

    public MySqlPlatformLoginThrottleAdapter(
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            PlatformLoginThrottleKeyHasher hasher,
            Duration sourceWindow,
            int sourceMaximumRequests,
            Duration accountFailureWindow,
            int accountFailureThreshold,
            Duration accountCooldown,
            Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
        this.transaction = new TransactionTemplate(
                Objects.requireNonNull(transactionManager, "transactionManager must not be null"));
        this.hasher = Objects.requireNonNull(hasher, "hasher must not be null");
        this.sourceWindow = positive(sourceWindow, "sourceWindow");
        this.accountFailureWindow = positive(accountFailureWindow, "accountFailureWindow");
        this.accountCooldown = positive(accountCooldown, "accountCooldown");
        if (sourceMaximumRequests < 1 || accountFailureThreshold < 1) {
            throw new IllegalArgumentException("Throttle thresholds must be positive");
        }
        this.sourceMaximumRequests = sourceMaximumRequests;
        this.accountFailureThreshold = accountFailureThreshold;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public Attempt beginAttempt(String normalizedEmail, String numericSourceAddress) {
        PlatformLoginThrottleKeyHasher.BucketKey account = hasher.hashAccountEmail(normalizedEmail);
        PlatformLoginThrottleKeyHasher.BucketKey source = hasher.hashSourceAddress(numericSourceAddress);
        Instant now = clock.instant();
        Instant sourceWindowStart = fixedWindowStart(now, sourceWindow);

        AttemptState state = Objects.requireNonNull(transaction.execute(status -> {
            jdbc.update(UPSERT_SOURCE, source.keyVersion(), source.digest(), utcDateTime(sourceWindowStart));
            Long count = jdbc.queryForObject("""
                    SELECT attempt_count
                    FROM platform_login_throttle_buckets
                    WHERE bucket_type = 'SOURCE'
                      AND key_version = ?
                      AND bucket_key_hash = ?
                      AND window_started_at = ?
                    FOR UPDATE
                    """, Long.class, source.keyVersion(), source.digest(), utcDateTime(sourceWindowStart));
            LocalDateTime blockedUntil = jdbc.queryForObject("""
                    SELECT MAX(blocked_until)
                    FROM platform_login_throttle_buckets
                    WHERE bucket_type = 'ACCOUNT'
                      AND key_version = ?
                      AND bucket_key_hash = ?
                      AND blocked_until > ?
                    """, LocalDateTime.class, account.keyVersion(), account.digest(), utcDateTime(now));
            return new AttemptState(
                    Objects.requireNonNull(count, "Source throttle count was not returned"),
                    blockedUntil == null ? null : blockedUntil.toInstant(ZoneOffset.UTC));
        }), "Platform throttle transaction returned no result");

        // Decide only after commit so denied requests still count toward source abuse limits.
        if (state.sourceAttemptCount() > sourceMaximumRequests
                || (state.accountBlockedUntil() != null && state.accountBlockedUntil().isAfter(now))) {
            throw new PlatformCredentialAuthenticationException();
        }
        return new AttemptToken(attemptOwner, account);
    }

    @Override
    public void recordFailedCredential(Attempt attempt) {
        AttemptToken token = consume(attempt);
        Instant now = clock.instant();
        Instant windowStart = fixedWindowStart(now, accountFailureWindow);
        Instant blockedUntil = now.plus(accountCooldown);
        transaction.executeWithoutResult(status -> jdbc.update(UPSERT_ACCOUNT_FAILURE,
                token.account().keyVersion(), token.account().digest(), utcDateTime(windowStart),
                accountFailureThreshold, utcDateTime(blockedUntil),
                accountFailureThreshold, utcDateTime(blockedUntil)));
    }

    @Override
    public void recordSuccessfulCredential(Attempt attempt) {
        AttemptToken token = consume(attempt);
        transaction.executeWithoutResult(status -> jdbc.update("""
                DELETE FROM platform_login_throttle_buckets
                WHERE bucket_type = 'ACCOUNT'
                  AND key_version = ?
                  AND bucket_key_hash = ?
                """, token.account().keyVersion(), token.account().digest()));
    }

    private AttemptToken consume(Attempt attempt) {
        if (!(attempt instanceof AttemptToken token) || token.owner() != attemptOwner) {
            throw new IllegalArgumentException("Platform throttle attempt was not issued by this adapter");
        }
        if (!token.completed().compareAndSet(false, true)) {
            throw new IllegalStateException("Platform throttle attempt has already been completed");
        }
        return token;
    }

    private static Duration positive(Duration value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isZero() || value.isNegative() || value.getSeconds() < 1) {
            throw new IllegalArgumentException(name + " must be at least one second");
        }
        return value;
    }

    private static Instant fixedWindowStart(Instant instant, Duration window) {
        long seconds = window.getSeconds();
        return Instant.ofEpochSecond(Math.floorDiv(instant.getEpochSecond(), seconds) * seconds);
    }

    private static LocalDateTime utcDateTime(Instant instant) {
        return LocalDateTime.ofInstant(instant.truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
    }

    private record AttemptState(long sourceAttemptCount, Instant accountBlockedUntil) {}
    private record AttemptToken(
            Object owner,
            PlatformLoginThrottleKeyHasher.BucketKey account,
            AtomicBoolean completed) implements Attempt {
        private AttemptToken(Object owner, PlatformLoginThrottleKeyHasher.BucketKey account) {
            this(owner, account, new AtomicBoolean());
        }
    }
}
