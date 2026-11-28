package com.zirocraft.zirologistics.wms.platform.identity.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable AES-256 key ring dedicated to platform-operator MFA secrets. */
public final class PlatformMfaKeyRing {
    private static final int KEY_BYTES = 32;
    private static final int MAX_KEYS = 16;

    private final int activeKeyVersion;
    private final Map<Integer, byte[]> keys;

    public PlatformMfaKeyRing(int activeKeyVersion, Map<Integer, byte[]> keys) {
        Objects.requireNonNull(keys, "keys must not be null");
        if (activeKeyVersion < 1 || keys.isEmpty() || keys.size() > MAX_KEYS) {
            throw new IllegalArgumentException("Platform MFA key ring configuration is invalid");
        }
        Map<Integer, byte[]> copy = new LinkedHashMap<>();
        keys.forEach((version, material) -> {
            if (version == null || version < 1 || version > 65_535) {
                throw new IllegalArgumentException("Platform MFA key versions must be positive SMALLINT values");
            }
            Objects.requireNonNull(material, "key material must not be null");
            if (material.length != KEY_BYTES) {
                throw new IllegalArgumentException("Platform MFA AES-256 keys must contain exactly 32 bytes");
            }
            copy.put(version, material.clone());
        });
        if (!copy.containsKey(activeKeyVersion)) {
            throw new IllegalArgumentException("Active platform MFA key version is unavailable");
        }
        this.activeKeyVersion = activeKeyVersion;
        this.keys = Map.copyOf(copy);
    }

    public int activeKeyVersion() {
        return activeKeyVersion;
    }

    /** Returns a defensive key copy; unknown versions never fall back to the active key. */
    public byte[] keyFor(int version) {
        byte[] key = keys.get(version);
        if (key == null) {
            throw new IllegalArgumentException("Platform MFA encryption key version is unavailable");
        }
        return key.clone();
    }
}
