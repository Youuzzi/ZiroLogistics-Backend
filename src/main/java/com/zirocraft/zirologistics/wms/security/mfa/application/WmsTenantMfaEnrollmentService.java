package com.zirocraft.zirologistics.wms.security.mfa.application;

import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Transactional tenant TOTP enrollment orchestration.
 *
 * This application service is deliberately not an HTTP controller. It is
 * available only when tenant MFA is explicitly enabled by deployment config.
 */
public final class WmsTenantMfaEnrollmentService {
    private static final Duration PENDING_TTL = Duration.ofMinutes(10);
    private static final int RECOVERY_CODE_COUNT = 10;
    private static final int RECOVERY_CODE_RANDOM_BYTES = 16;
    private static final String ISSUER = "ZiroCraft WMS";

    private final WmsTenantMfaFactorLifecyclePort factors;
    private final WmsTenantMfaReauthenticationService reauthentication;
    private final WmsTenantTotpService totp;
    private final WmsTenantMfaRecoveryCodeStoragePort recoveryStorage;
    private final WmsTenantMfaRecoveryCodeHasher recoveryHasher;
    private final WmsTenantMfaReauthenticationThrottleService throttle;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecureRandom random;

    public WmsTenantMfaEnrollmentService(
            WmsTenantMfaFactorLifecyclePort factors,
            WmsTenantMfaReauthenticationService reauthentication,
            WmsTenantTotpService totp,
            WmsTenantMfaRecoveryCodeStoragePort recoveryStorage,
            WmsTenantMfaRecoveryCodeHasher recoveryHasher,
            WmsTenantMfaReauthenticationThrottleService throttle,
            PlatformTransactionManager transactionManager,
            Clock clock,
            SecureRandom random) {
        this(factors, reauthentication, totp, recoveryStorage, recoveryHasher, throttle,
                new TransactionTemplate(Objects.requireNonNull(transactionManager)), clock, random);
    }

    WmsTenantMfaEnrollmentService(
            WmsTenantMfaFactorLifecyclePort factors,
            WmsTenantMfaReauthenticationService reauthentication,
            WmsTenantTotpService totp,
            WmsTenantMfaRecoveryCodeStoragePort recoveryStorage,
            WmsTenantMfaRecoveryCodeHasher recoveryHasher,
            WmsTenantMfaReauthenticationThrottleService throttle,
            TransactionTemplate transaction,
            Clock clock,
            SecureRandom random) {
        this.factors = Objects.requireNonNull(factors);
        this.reauthentication = Objects.requireNonNull(reauthentication);
        this.totp = Objects.requireNonNull(totp);
        this.recoveryStorage = Objects.requireNonNull(recoveryStorage);
        this.recoveryHasher = Objects.requireNonNull(recoveryHasher);
        this.throttle = Objects.requireNonNull(throttle);
        this.transaction = Objects.requireNonNull(transaction);
        this.clock = Objects.requireNonNull(clock);
        this.random = Objects.requireNonNull(random);
    }

    /**
     * Consumes the purpose-bound password grant and creates PENDING factor
     * material in the same transaction. The provisioning URI is returned once.
     */
    public EnrollmentStart start(WmsAuthenticatedPrincipal principal, String reauthenticationGrant) {
        Objects.requireNonNull(principal, "principal must not be null");
        UUID factorPublicId = UUID.randomUUID();
        byte[] seed = totp.generateSecret();
        try {
            WmsTenantTotpService.EncryptedSecret encrypted = totp.encryptSecret(userUuid(principal), seed);
            Instant createdAt = clock.instant();
            Instant expiresAt = createdAt.plus(PENDING_TTL);
            String provisioningUri = totp.provisioningUri(
                    seed, principal.userPublicId(), ISSUER);
            transaction.executeWithoutResult(status -> {
                reauthentication.consume(principal, reauthenticationGrant,
                        WmsTenantMfaReauthenticationPurpose.MFA_FACTOR_ENROLLMENT);
                factors.createPendingFactor(principal.userPublicId(), factorPublicId,
                        encrypted.keyVersion(), encrypted.nonce(), encrypted.ciphertext(),
                        createdAt, expiresAt);
            });
            return new EnrollmentStart(factorPublicId, provisioningUri, expiresAt);
        } finally {
            Arrays.fill(seed, (byte) 0);
        }
    }

    /**
     * Confirms a pending factor and replaces its recovery-code set atomically.
     * Invalid TOTP is returned from the transaction (rather than thrown inside
     * it), so the transaction completes before the durable throttle write occurs.
     */
    public EnrollmentConfirmation confirm(
            WmsAuthenticatedPrincipal principal, UUID factorPublicId, String submittedCode) {
        Objects.requireNonNull(principal, "principal must not be null");
        Objects.requireNonNull(factorPublicId, "factorPublicId must not be null");
        Instant now = clock.instant();

        ConfirmationAttempt attempt = transaction.execute(status -> {
            WmsTenantMfaPendingFactor pending = factors.findPendingFactor(
                    principal.userPublicId(), factorPublicId, now)
                    .orElseThrow(WmsTenantMfaReauthenticationRejectedException::new);

            byte[] seed = totp.decryptSecret(userUuid(principal),
                    new WmsTenantTotpService.EncryptedSecret(
                            pending.encryptionKeyVersion(), pending.nonce(), pending.encryptedSeed()));
            try {
                var matchedStep = totp.verify(seed, submittedCode == null ? "" : submittedCode, now);
                if (matchedStep.isEmpty()) {
                    return ConfirmationAttempt.rejected();
                }

                List<String> plaintextCodes = generateRecoveryCodes();
                List<WmsTenantMfaRecoveryCodeHasher.RecoveryCodeDigest> digests = plaintextCodes.stream()
                        .map(recoveryHasher::digestForLookup)
                        .toList();

                if (!factors.activatePendingFactor(principal.userPublicId(), factorPublicId,
                        matchedStep.getAsLong(), now)) {
                    return ConfirmationAttempt.rejected();
                }
                if (!recoveryStorage.replaceRecoveryCodes(
                        principal.userPublicId(), factorPublicId, digests, now)) {
                    throw new IllegalStateException("Unable to persist tenant MFA recovery codes");
                }
                return ConfirmationAttempt.accepted(plaintextCodes);
            } finally {
                Arrays.fill(seed, (byte) 0);
            }
        });

        if (attempt == null || !attempt.accepted()) {
            // This call runs after the confirmation transaction has completed.
            // The throttle adapter's independent transaction therefore survives
            // the rejected confirmation and cannot be erased by its rollback.
            throttle.recordFailure(principal.userPublicId());
            throw new WmsTenantMfaReauthenticationRejectedException();
        }
        return new EnrollmentConfirmation(attempt.recoveryCodes(), now);
    }

    private static UUID userUuid(WmsAuthenticatedPrincipal principal) {
        try {
            return UUID.fromString(principal.userPublicId());
        } catch (IllegalArgumentException invalidIdentity) {
            throw new WmsTenantMfaReauthenticationRejectedException();
        }
    }

    private List<String> generateRecoveryCodes() {
        Set<String> unique = new LinkedHashSet<>();
        while (unique.size() < RECOVERY_CODE_COUNT) {
            byte[] entropy = new byte[RECOVERY_CODE_RANDOM_BYTES];
            random.nextBytes(entropy);
            try {
                unique.add(HexFormat.of().withUpperCase().formatHex(entropy));
            } finally {
                Arrays.fill(entropy, (byte) 0);
            }
        }
        return List.copyOf(new ArrayList<>(unique));
    }

    public record EnrollmentStart(UUID factorPublicId, String provisioningUri, Instant expiresAt) {
        public EnrollmentStart {
            Objects.requireNonNull(factorPublicId);
            if (provisioningUri == null || !provisioningUri.startsWith("otpauth://totp/")) {
                throw new IllegalArgumentException("Provisioning URI is invalid");
            }
            Objects.requireNonNull(expiresAt);
        }
    }

    public record EnrollmentConfirmation(List<String> recoveryCodes, Instant activatedAt) {
        public EnrollmentConfirmation {
            recoveryCodes = List.copyOf(recoveryCodes);
            if (recoveryCodes.size() != RECOVERY_CODE_COUNT
                    || recoveryCodes.stream().anyMatch(code -> code == null || !code.matches("[A-F0-9]{32}"))) {
                throw new IllegalArgumentException("Recovery-code set is invalid");
            }
            Objects.requireNonNull(activatedAt);
        }
    }

    private record ConfirmationAttempt(boolean accepted, List<String> recoveryCodes) {
        static ConfirmationAttempt rejected() {
            return new ConfirmationAttempt(false, List.of());
        }
        static ConfirmationAttempt accepted(List<String> codes) {
            return new ConfirmationAttempt(true, List.copyOf(codes));
        }
    }
}
