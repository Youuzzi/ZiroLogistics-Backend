package com.zirocraft.zirologistics.wms.security.mfa.application;

import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WmsTenantMfaEnrollmentServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID USER_ID = UUID.fromString("6a2b9c38-2d20-4bb2-a1c3-6d87001f4a51");
    private WmsTenantMfaFactorLifecyclePort factors;
    private WmsTenantMfaReauthenticationService reauthentication;
    private WmsTenantMfaRecoveryCodeStoragePort recoveryStorage;
    private WmsTenantMfaReauthenticationThrottleService throttle;
    private PlatformTransactionManager transactionManager;
    private WmsTenantTotpService totp;
    private WmsTenantMfaRecoveryCodeHasher hasher;
    private WmsTenantMfaEnrollmentService service;
    private WmsAuthenticatedPrincipal principal;

    @BeforeEach
    void setUp() {
        factors = mock(WmsTenantMfaFactorLifecyclePort.class);
        reauthentication = mock(WmsTenantMfaReauthenticationService.class);
        recoveryStorage = mock(WmsTenantMfaRecoveryCodeStoragePort.class);
        throttle = mock(WmsTenantMfaReauthenticationThrottleService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        totp = new WmsTenantTotpService(new WmsTenantMfaKeyRing(
                "v1", Map.of("v1", new byte[32])));
        hasher = new WmsTenantMfaRecoveryCodeHasher("v1", Map.of("v1", new byte[32]));
        principal = new WmsAuthenticatedPrincipal(USER_ID.toString(), 9L, "tenant-public-id",
                11L, "membership-public-id", 3L, Set.of("WMS_MFA_MANAGE"));
        service = new WmsTenantMfaEnrollmentService(
                factors, reauthentication, totp, recoveryStorage, hasher, throttle,
                transactionManager, Clock.fixed(NOW, ZoneOffset.UTC), new SecureRandom());
    }

    @Test
    void consumesGrantAndCreatesPendingFactorInsideOneTransaction() {
        var result = service.start(principal, "one-time-grant");

        assertEquals(NOW.plusSeconds(600), result.expiresAt());
        assertTrue(result.provisioningUri().startsWith("otpauth://totp/"));
        assertNotNull(result.factorPublicId());
        org.mockito.InOrder order = inOrder(reauthentication, factors, transactionManager);
        order.verify(reauthentication).consume(principal, "one-time-grant",
                WmsTenantMfaReauthenticationPurpose.MFA_FACTOR_ENROLLMENT);
        order.verify(factors).createPendingFactor(eq(USER_ID.toString()), eq(result.factorPublicId()),
                eq("v1"), any(byte[].class), any(byte[].class), eq(NOW), eq(NOW.plusSeconds(600)));
        order.verify(transactionManager).commit(any());
    }

    @Test
    void validTotpActivatesFactorAndPersistsKeyedRecoveryDigestsInSameTransaction() {
        UUID factorId = UUID.randomUUID();
        byte[] seed = totp.generateSecret();
        var encrypted = totp.encryptSecret(USER_ID, seed);
        when(factors.findPendingFactor(principal.userPublicId(), factorId, NOW))
                .thenReturn(Optional.of(new WmsTenantMfaPendingFactor(
                        31L, factorId, encrypted.keyVersion(), encrypted.nonce(),
                        encrypted.ciphertext(), NOW.plusSeconds(600))));
        when(factors.activatePendingFactor(principal.userPublicId(), factorId, NOW.getEpochSecond() / 30L, NOW)).thenReturn(true);
        when(recoveryStorage.replaceRecoveryCodes(eq(principal.userPublicId()), eq(factorId),
                anyList(), eq(NOW))).thenReturn(true);

        String code = totp.codeAt(seed, NOW);
        var result = service.confirm(principal, factorId, code);

        assertEquals(10, result.recoveryCodes().size());
        assertTrue(result.recoveryCodes().stream().allMatch(value -> value.matches("[A-F0-9]{32}")));
        org.mockito.ArgumentCaptor<List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest>> captor =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(recoveryStorage).replaceRecoveryCodes(eq(principal.userPublicId()), eq(factorId),
                captor.capture(), eq(NOW));
        assertEquals(10, captor.getValue().size());
        assertTrue(captor.getValue().stream().allMatch(digest -> digest.digest().length == 32));
        verify(throttle, never()).recordFailure(anyString());
        verify(transactionManager).commit(any());
        java.util.Arrays.fill(seed, (byte) 0);
    }

    @Test
    void rejectedTotpIsThrottledOnlyAfterConfirmationTransactionCommits() {
        UUID factorId = UUID.randomUUID();
        byte[] seed = totp.generateSecret();
        var encrypted = totp.encryptSecret(USER_ID, seed);
        when(factors.findPendingFactor(principal.userPublicId(), factorId, NOW))
                .thenReturn(Optional.of(new WmsTenantMfaPendingFactor(
                        31L, factorId, encrypted.keyVersion(), encrypted.nonce(),
                        encrypted.ciphertext(), NOW.plusSeconds(600))));

        assertThrows(WmsTenantMfaReauthenticationRejectedException.class,
                () -> service.confirm(principal, factorId, "000000"));

        org.mockito.InOrder order = inOrder(transactionManager, throttle);
        order.verify(transactionManager).commit(any());
        order.verify(throttle).recordFailure(principal.userPublicId());
        verify(factors, never()).activatePendingFactor(anyString(), any(), anyLong(), any());
        verify(recoveryStorage, never()).replaceRecoveryCodes(anyString(), any(), anyList(), any());
        java.util.Arrays.fill(seed, (byte) 0);
    }

    @Test
    void recoveryPersistenceFailureRollsBackFactorActivation() {
        UUID factorId = UUID.randomUUID();
        byte[] seed = totp.generateSecret();
        var encrypted = totp.encryptSecret(USER_ID, seed);
        when(factors.findPendingFactor(principal.userPublicId(), factorId, NOW))
                .thenReturn(Optional.of(new WmsTenantMfaPendingFactor(
                        31L, factorId, encrypted.keyVersion(), encrypted.nonce(),
                        encrypted.ciphertext(), NOW.plusSeconds(600))));
        when(factors.activatePendingFactor(principal.userPublicId(), factorId, NOW.getEpochSecond() / 30L, NOW)).thenReturn(true);
        when(recoveryStorage.replaceRecoveryCodes(eq(principal.userPublicId()), eq(factorId),
                anyList(), eq(NOW))).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> service.confirm(principal, factorId, totp.codeAt(seed, NOW)));

        verify(transactionManager).rollback(any());
        verify(transactionManager, never()).commit(any());
        verify(throttle, never()).recordFailure(anyString());
        java.util.Arrays.fill(seed, (byte) 0);
    }
}
