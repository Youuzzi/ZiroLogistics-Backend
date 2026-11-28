package com.zirocraft.zirologistics.wms.platform.identity.application;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * RFC 6238 TOTP verifier for platform-operator MFA.
 *
 * Returns the matched time-step so a persistence boundary can atomically reject
 * replayed steps. This class deliberately does not persist credentials, issue
 * challenges, or mark an operator MFA-authenticated.
 */
public final class PlatformTotpVerifier {
    private static final long STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int DEFAULT_WINDOW_STEPS = 1;
    private static final int MIN_SECRET_BYTES = 20;
    private static final long CODE_MODULUS = 1_000_000L;

    private final int allowedWindowSteps;

    public PlatformTotpVerifier() {
        this(DEFAULT_WINDOW_STEPS);
    }

    public PlatformTotpVerifier(int allowedWindowSteps) {
        if (allowedWindowSteps < 0 || allowedWindowSteps > 2) {
            throw new IllegalArgumentException("allowedWindowSteps must be between 0 and 2");
        }
        this.allowedWindowSteps = allowedWindowSteps;
    }

    public OptionalLong verify(byte[] secret, String submittedCode, long epochSecond) {
        Objects.requireNonNull(secret, "secret must not be null");
        if (secret.length < MIN_SECRET_BYTES || epochSecond < 0
                || submittedCode == null || !submittedCode.matches("[0-9]{6}")) {
            return OptionalLong.empty();
        }

        long currentStep = epochSecond / STEP_SECONDS;
        byte[] submitted = submittedCode.getBytes(StandardCharsets.US_ASCII);
        for (int offset = -allowedWindowSteps; offset <= allowedWindowSteps; offset++) {
            if ((offset < 0 && currentStep < -offset)
                    || (offset > 0 && currentStep > Long.MAX_VALUE - offset)) {
                continue;
            }
            long candidateStep = currentStep + offset;
            byte[] expected = generate(secret, candidateStep);
            if (MessageDigest.isEqual(expected, submitted)) {
                return OptionalLong.of(candidateStep);
            }
        }
        return OptionalLong.empty();
    }

    private static byte[] generate(byte[] secret, long timeStep) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(timeStep).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            int otp = (int) (binary % CODE_MODULUS);
            return String.format(java.util.Locale.ROOT, "%06d", otp)
                    .getBytes(StandardCharsets.US_ASCII);
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException("Required TOTP cryptography is unavailable", unavailable);
        }
    }
}
