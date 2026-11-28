package com.zirocraft.zirologistics.wms.security.mfa.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Durable, account-scoped abuse control for sensitive password reauthentication. */
public final class WmsTenantMfaReauthenticationThrottleService {
    static final int FAILURE_LIMIT = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final WmsTenantMfaThrottleStoragePort storage;
    private final WmsTenantMfaThrottleKeyHasher keyHasher;
    private final Clock clock;

    public WmsTenantMfaReauthenticationThrottleService(
            WmsTenantMfaThrottleStoragePort storage,
            WmsTenantMfaThrottleKeyHasher keyHasher,
            Clock clock) {
        this.storage = Objects.requireNonNull(storage);
        this.keyHasher = Objects.requireNonNull(keyHasher);
        this.clock = Objects.requireNonNull(clock);
    }

    public void rejectIfBlocked(String userPublicId) {
        Instant now = clock.instant();
        Instant windowStart = windowStart(now);
        storage.findDecision(keyHasher.hashAccount(userPublicId), windowStart)
                .filter(decision -> decision.blockedAt(now))
                .ifPresent(decision -> { throw new WmsTenantMfaReauthenticationRejectedException(); });
    }

    public void recordFailure(String userPublicId) {
        Instant now = clock.instant();
        Instant windowStart = windowStart(now);
        Instant blockUntil = windowStart.plus(WINDOW);
        WmsTenantMfaThrottleDecision decision = storage.recordAttempt(
                keyHasher.hashAccount(userPublicId), windowStart, FAILURE_LIMIT, blockUntil, now);
        if (decision.blockedAt(now)) {
            throw new WmsTenantMfaReauthenticationRejectedException();
        }
    }

    static Instant windowStart(Instant instant) {
        long windowSeconds = WINDOW.toSeconds();
        return Instant.ofEpochSecond(Math.floorDiv(instant.getEpochSecond(), windowSeconds) * windowSeconds);
    }
}
