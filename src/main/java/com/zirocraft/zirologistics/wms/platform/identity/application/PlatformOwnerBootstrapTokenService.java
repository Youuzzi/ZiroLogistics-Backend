package com.zirocraft.zirologistics.wms.platform.identity.application;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Issues opaque, high-entropy one-time Platform Owner enrollment tokens.
 *
 * Only a keyed HMAC-SHA-256 digest and its key version are intended for
 * persistence. The raw bearer token is returned once to the caller so it can
 * be placed in an encrypted email-outbox payload; it must never be logged.
 * This key ring is independent from MFA encryption and password hashing.
 */
public final class PlatformOwnerBootstrapTokenService {
    private static final int TOKEN_BYTES = 32;
    private static final int DIGEST_BYTES = 32;
    private static final int MIN_KEY_BYTES = 32;
    private static final int MAX_KEYS = 8;
    private static final byte[] DOMAIN = "ZIRO_PLATFORM_OWNER_BOOTSTRAP_TOKEN_V1"
            .getBytes(StandardCharsets.US_ASCII);

    private final int activeKeyVersion;
    private final Map<Integer, byte[]> keys;
    private final SecureRandom random;

    public PlatformOwnerBootstrapTokenService(int activeKeyVersion, Map<Integer, byte[]> keys) {
        this(activeKeyVersion, keys, new SecureRandom());
    }

    PlatformOwnerBootstrapTokenService(int activeKeyVersion, Map<Integer, byte[]> keys, SecureRandom random) {
        Objects.requireNonNull(keys, "keys must not be null");
        this.random = Objects.requireNonNull(random, "random must not be null");
        if (activeKeyVersion < 1 || activeKeyVersion > 65_535
                || keys.isEmpty() || keys.size() > MAX_KEYS) {
            throw new IllegalArgumentException("Platform bootstrap token key ring configuration is invalid");
        }
        Map<Integer, byte[]> copy = new LinkedHashMap<>();
        keys.forEach((version, material) -> {
            if (version == null || version < 1 || version > 65_535) {
                throw new IllegalArgumentException("Platform bootstrap token key version is invalid");
            }
            Objects.requireNonNull(material, "key material must not be null");
            if (material.length < MIN_KEY_BYTES || material.length > 64) {
                throw new IllegalArgumentException("Platform bootstrap token HMAC keys must contain 32 to 64 bytes");
            }
            copy.put(version, material.clone());
        });
        if (!copy.containsKey(activeKeyVersion)) {
            throw new IllegalArgumentException("Active platform bootstrap token key is unavailable");
        }
        this.activeKeyVersion = activeKeyVersion;
        this.keys = Map.copyOf(copy);
    }

    /** Issues a 256-bit URL-safe bearer token and its persistence-safe digest. */
    public IssuedToken issue() {
        byte[] tokenBytes = new byte[TOKEN_BYTES];
        random.nextBytes(tokenBytes);
        byte[] tokenDigest = null;
        try {
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
            tokenDigest = digest(tokenBytes, activeKeyVersion);
            return new IssuedToken(token, tokenDigest, activeKeyVersion);
        } finally {
            Arrays.fill(tokenBytes, (byte) 0);
            if (tokenDigest != null) Arrays.fill(tokenDigest, (byte) 0);
        }
    }

    /** Verifies against the stored digest using its recorded key version. */
    public boolean matches(String presentedToken, byte[] expectedDigest, int keyVersion) {
        if (expectedDigest == null || expectedDigest.length != DIGEST_BYTES
                || keyVersion < 1 || keyVersion > 65_535
                || presentedToken == null || presentedToken.length() != 43) {
            return false;
        }
        byte[] tokenBytes;
        try {
            tokenBytes = Base64.getUrlDecoder().decode(presentedToken);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        if (tokenBytes.length != TOKEN_BYTES
                || !Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes).equals(presentedToken)) {
            Arrays.fill(tokenBytes, (byte) 0);
            return false;
        }
        try {
            byte[] actual = digest(tokenBytes, keyVersion);
            try {
                return MessageDigest.isEqual(actual, expectedDigest);
            } finally {
                Arrays.fill(actual, (byte) 0);
            }
        } catch (IllegalArgumentException unavailableKey) {
            return false;
        } finally {
            Arrays.fill(tokenBytes, (byte) 0);
        }
    }

    private byte[] digest(byte[] tokenBytes, int version) {
        byte[] key = keys.get(version);
        if (key == null) {
            throw new IllegalArgumentException("Platform bootstrap token key version is unavailable");
        }
        byte[] keyCopy = key.clone();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keyCopy, "HmacSHA256"));
            mac.update(DOMAIN);
            mac.update((byte) 0);
            mac.update((byte) (version >>> 8));
            mac.update((byte) version);
            return mac.doFinal(tokenBytes);
        } catch (java.security.GeneralSecurityException impossible) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable", impossible);
        } finally {
            Arrays.fill(keyCopy, (byte) 0);
        }
    }

    public record IssuedToken(String rawToken, byte[] digest, int keyVersion) {
        public IssuedToken {
            Objects.requireNonNull(rawToken, "rawToken must not be null");
            digest = Objects.requireNonNull(digest, "digest must not be null").clone();
            if (rawToken.length() != 43 || digest.length != DIGEST_BYTES
                    || keyVersion < 1 || keyVersion > 65_535) {
                throw new IllegalArgumentException("Issued platform bootstrap token is invalid");
            }
        }
        @Override public byte[] digest() { return digest.clone(); }
        @Override public String toString() {
            return "IssuedToken[rawToken=<redacted>, digest=<redacted>, keyVersion=" + keyVersion + "]";
        }
    }
}
