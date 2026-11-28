package com.zirocraft.zirologistics.wms.platform.identity.application;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Authenticated encryption for platform identity email-outbox payloads. */
public final class PlatformEmailOutboxPayloadCryptography {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_CIPHERTEXT_BYTES = 8192;
    private static final int MAX_PLAINTEXT_BYTES = MAX_CIPHERTEXT_BYTES - (TAG_BITS / 8);
    private static final byte[] DOMAIN =
            "ZIRO_PLATFORM_IDENTITY_EMAIL_OUTBOX_V1".getBytes(StandardCharsets.US_ASCII);

    private final int activeKeyVersion;
    private final Map<Integer, byte[]> keys;
    private final SecureRandom random;

    public PlatformEmailOutboxPayloadCryptography(int activeKeyVersion, Map<Integer, byte[]> keys) {
        this(activeKeyVersion, keys, new SecureRandom());
    }

    PlatformEmailOutboxPayloadCryptography(int activeKeyVersion, Map<Integer, byte[]> keys,
                                            SecureRandom random) {
        Objects.requireNonNull(keys, "keys must not be null");
        this.random = Objects.requireNonNull(random, "random must not be null");
        if (activeKeyVersion < 1 || activeKeyVersion > 65_535
                || keys.isEmpty() || keys.size() > 16) {
            throw new IllegalArgumentException("Platform email outbox key-ring configuration is invalid");
        }
        Map<Integer, byte[]> copy = new LinkedHashMap<>();
        keys.forEach((version, material) -> {
            if (version == null || version < 1 || version > 65_535) {
                throw new IllegalArgumentException("Platform email outbox key version is invalid");
            }
            Objects.requireNonNull(material, "key material must not be null");
            if (material.length != 32) {
                throw new IllegalArgumentException("Platform email outbox AES-256 keys must contain 32 bytes");
            }
            copy.put(version, material.clone());
        });
        if (!copy.containsKey(activeKeyVersion)) {
            throw new IllegalArgumentException("Active platform email outbox key is unavailable");
        }
        this.activeKeyVersion = activeKeyVersion;
        this.keys = Map.copyOf(copy);
    }

    public EncryptedPayload encrypt(String messageType, String recipientEmail, byte[] plaintext) {
        validateContext(messageType, recipientEmail);
        Objects.requireNonNull(plaintext, "plaintext must not be null");
        if (plaintext.length == 0 || plaintext.length > MAX_PLAINTEXT_BYTES) {
            throw new IllegalArgumentException("Platform email payload size is invalid");
        }

        int version = activeKeyVersion;
        byte[] key = keyFor(version);
        byte[] nonce = new byte[NONCE_BYTES];
        byte[] cleartext = plaintext.clone();
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(messageType, recipientEmail, version));
            return new EncryptedPayload(version, nonce, cipher.doFinal(cleartext));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Unable to encrypt platform email outbox payload", failure);
        } finally {
            Arrays.fill(key, (byte) 0);
            Arrays.fill(cleartext, (byte) 0);
            Arrays.fill(nonce, (byte) 0);
        }
    }

    public byte[] decrypt(String messageType, String recipientEmail, EncryptedPayload payload) {
        validateContext(messageType, recipientEmail);
        Objects.requireNonNull(payload, "payload must not be null");
        byte[] key = keyFor(payload.keyVersion());
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, payload.nonce()));
            cipher.updateAAD(associatedData(messageType, recipientEmail, payload.keyVersion()));
            return cipher.doFinal(payload.ciphertext());
        } catch (javax.crypto.AEADBadTagException authenticationFailure) {
            throw new IllegalArgumentException("Platform email outbox payload authentication failed");
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Unable to decrypt platform email outbox payload", failure);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private byte[] keyFor(int version) {
        byte[] key = keys.get(version);
        if (key == null) {
            throw new IllegalArgumentException("Platform email outbox encryption key version is unavailable");
        }
        return key.clone();
    }

    private static void validateContext(String messageType, String recipientEmail) {
        Objects.requireNonNull(messageType, "messageType must not be null");
        Objects.requireNonNull(recipientEmail, "recipientEmail must not be null");
        if (!"OWNER_ENROLLMENT".equals(messageType)
                || recipientEmail.isBlank() || recipientEmail.length() > 255
                || !recipientEmail.equals(recipientEmail.trim())) {
            throw new IllegalArgumentException("Platform email outbox context is invalid");
        }
    }

    private static byte[] associatedData(String messageType, String recipientEmail, int version) {
        byte[] type = messageType.getBytes(StandardCharsets.US_ASCII);
        byte[] recipient = recipientEmail.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(DOMAIN.length + 1 + type.length + 1
                        + Integer.BYTES + recipient.length)
                .put(DOMAIN).put((byte) 0).put(type).put((byte) 0)
                .putInt(version).put(recipient).array();
    }

    public record EncryptedPayload(int keyVersion, byte[] nonce, byte[] ciphertext) {
        public EncryptedPayload {
            if (keyVersion < 1 || keyVersion > 65_535) {
                throw new IllegalArgumentException("Platform email outbox key version is invalid");
            }
            nonce = Objects.requireNonNull(nonce, "nonce must not be null").clone();
            ciphertext = Objects.requireNonNull(ciphertext, "ciphertext must not be null").clone();
            if (nonce.length != NONCE_BYTES || ciphertext.length < 17
                    || ciphertext.length > MAX_CIPHERTEXT_BYTES) {
                throw new IllegalArgumentException("Platform email outbox encrypted payload dimensions are invalid");
            }
        }
        @Override public byte[] nonce() { return nonce.clone(); }
        @Override public byte[] ciphertext() { return ciphertext.clone(); }
    }
}
