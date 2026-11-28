package com.zirocraft.zirologistics.wms.security.mfa.application;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Keyed, domain-separated recovery-code digest utility.
 *
 * Recovery codes must never be stored or logged in plaintext. The caller is
 * responsible for atomically consuming the returned digest in the same database
 * transaction as the protected recovery operation.
 */
public final class WmsTenantMfaRecoveryCodeHasher {
    private static final String ALGORITHM = "HmacSHA256";
    private static final String DOMAIN = "zirologistics:wms:tenant-mfa:recovery-code:v1";
    private static final int MIN_KEY_BYTES = 32;
    private static final int MAX_KEYS = 16;
    private static final int CODE_HEX_CHARACTERS = 32;

    private final String activeKeyVersion;
    private final Map<String, byte[]> keys;

    public WmsTenantMfaRecoveryCodeHasher(String activeKeyVersion, Map<String, byte[]> keys) {
        if (activeKeyVersion == null || !activeKeyVersion.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Active recovery-code digest key version is invalid");
        }
        Objects.requireNonNull(keys, "keys must not be null");
        if (keys.isEmpty() || keys.size() > MAX_KEYS) {
            throw new IllegalArgumentException("Recovery-code digest key ring must contain between 1 and 16 keys");
        }
        Map<String, byte[]> copy = new LinkedHashMap<>();
        keys.forEach((version, material) -> {
            if (version == null || !version.matches("[A-Za-z0-9._-]{1,64}")) {
                throw new IllegalArgumentException("Recovery-code digest key version is invalid");
            }
            Objects.requireNonNull(material, "Recovery-code digest key material must not be null");
            if (material.length < MIN_KEY_BYTES) {
                throw new IllegalArgumentException("Recovery-code digest key must contain at least 32 bytes");
            }
            copy.put(version, material.clone());
        });
        if (!copy.containsKey(activeKeyVersion)) {
            throw new IllegalArgumentException("Active recovery-code digest key is missing from key ring");
        }
        this.activeKeyVersion = activeKeyVersion;
        this.keys = Map.copyOf(copy);
    }

    public String activeKeyVersion() {
        return activeKeyVersion;
    }

    /** Returns version identifiers only; key material is never exposed. */
    public Set<String> availableKeyVersions() {
        return keys.keySet();
    }

    /**
     * Computes a digest for database lookup using the active key version.
     * Recovery codes contain 128 bits of random entropy, represented as 32 hex
     * characters. Optional grouping separators and letter case are normalized.
     */
    public RecoveryCodeDigest digestForLookup(String code) {
        String normalized = normalize(code);
        byte[] key = keys.get(activeKeyVersion).clone();
        try {
            return new RecoveryCodeDigest(activeKeyVersion, calculate(key, normalized));
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Computes a digest with a retained key version when validating stored
     * records during key rotation. Unknown versions fail closed.
     */
    public RecoveryCodeDigest digest(String keyVersion, String code) {
        byte[] key = keys.get(keyVersion);
        if (key == null) {
            throw new IllegalArgumentException("Recovery-code digest key version is unavailable");
        }
        return new RecoveryCodeDigest(keyVersion, calculate(key.clone(), normalize(code)));
    }

    private static String normalize(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Recovery code must not be null");
        }
        String normalized = code.replace("-", "").replace(" ", "")
                .toUpperCase(java.util.Locale.ROOT);
        if (!normalized.matches("[A-F0-9]{" + CODE_HEX_CHARACTERS + "}")) {
            throw new IllegalArgumentException("Recovery code format is invalid");
        }
        return normalized;
    }

    private static byte[] calculate(byte[] keyBytes, String normalizedCode) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(keyBytes, ALGORITHM));
            return mac.doFinal((DOMAIN + ":" + normalizedCode).getBytes(StandardCharsets.US_ASCII));
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to calculate tenant MFA recovery-code digest", failure);
        } finally {
            Arrays.fill(keyBytes, (byte) 0);
        }
    }

    public record RecoveryCodeDigest(String keyVersion, byte[] digest) {
        public RecoveryCodeDigest {
            if (keyVersion == null || !keyVersion.matches("[A-Za-z0-9._-]{1,64}")) {
                throw new IllegalArgumentException("Recovery-code digest key version is invalid");
            }
            Objects.requireNonNull(digest, "digest must not be null");
            if (digest.length != 32) {
                throw new IllegalArgumentException("Recovery-code digest must contain 32 bytes");
            }
            digest = digest.clone();
        }

        @Override
        public byte[] digest() {
            return digest.clone();
        }

        public String digestHex() {
            return HexFormat.of().formatHex(digest);
        }
    }
}
