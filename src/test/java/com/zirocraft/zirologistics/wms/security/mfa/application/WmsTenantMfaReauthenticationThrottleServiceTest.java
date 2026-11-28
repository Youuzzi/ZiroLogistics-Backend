package com.zirocraft.zirologistics.wms.security.mfa.application;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WmsTenantMfaReauthenticationThrottleServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-28T10:07:00Z");

    @Test
    void fixedWindowStartsAtUtcQuarterHourBoundaryAndFailureCounterIsAccountScoped() {
        WmsTenantMfaThrottleStoragePort storage = mock(WmsTenantMfaThrottleStoragePort.class);
        WmsTenantMfaThrottleKeyHasher hasher = new WmsTenantMfaThrottleKeyHasher(1, new byte[32]);
        WmsTenantMfaReauthenticationThrottleService service =
                new WmsTenantMfaReauthenticationThrottleService(storage, hasher,
                        Clock.fixed(NOW, ZoneOffset.UTC));
        WmsTenantMfaThrottleBucketKey key = hasher.hashAccount("user-public-id");
        Instant window = Instant.parse("2026-11-28T10:00:00Z");
        Instant lockUntil = Instant.parse("2026-11-28T10:22:00Z");
        when(storage.recordAttempt(eq(key), eq(window), eq(5), eq(lockUntil), eq(NOW)))
                .thenReturn(new WmsTenantMfaThrottleDecision(1, null));

        service.recordFailure("user-public-id");

        verify(storage).recordAttempt(key, window, 5, lockUntil, NOW);
    }

    @Test
    void rejectsRequestsWhenStoredBlockIsActive() {
        WmsTenantMfaThrottleStoragePort storage = mock(WmsTenantMfaThrottleStoragePort.class);
        WmsTenantMfaThrottleKeyHasher hasher = new WmsTenantMfaThrottleKeyHasher(1, new byte[32]);
        WmsTenantMfaReauthenticationThrottleService service =
                new WmsTenantMfaReauthenticationThrottleService(storage, hasher,
                        Clock.fixed(NOW, ZoneOffset.UTC));
        WmsTenantMfaThrottleBucketKey key = hasher.hashAccount("user-public-id");
        when(storage.findDecision(eq(key), eq(Instant.parse("2026-11-28T10:00:00Z"))))
                .thenReturn(Optional.of(new WmsTenantMfaThrottleDecision(5,
                        Instant.parse("2026-11-28T10:15:00Z"))));

        assertThrows(WmsTenantMfaReauthenticationRejectedException.class,
                () -> service.rejectIfBlocked("user-public-id"));
        verify(storage, never()).recordAttempt(any(), any(), anyInt(), any(), any());
    }

    @Test
    void doesNotRejectWhenBlockDeadlineHasExpired() {
        WmsTenantMfaThrottleStoragePort storage = mock(WmsTenantMfaThrottleStoragePort.class);
        WmsTenantMfaThrottleKeyHasher hasher = new WmsTenantMfaThrottleKeyHasher(1, new byte[32]);
        WmsTenantMfaReauthenticationThrottleService service =
                new WmsTenantMfaReauthenticationThrottleService(storage, hasher,
                        Clock.fixed(NOW, ZoneOffset.UTC));
        WmsTenantMfaThrottleBucketKey key = hasher.hashAccount("user-public-id");
        when(storage.findDecision(eq(key), any())).thenReturn(
                Optional.of(new WmsTenantMfaThrottleDecision(5, NOW)));

        assertDoesNotThrow(() -> service.rejectIfBlocked("user-public-id"));
    }
}
