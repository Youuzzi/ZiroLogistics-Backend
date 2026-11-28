package com.zirocraft.zirologistics.wms.platform.identity.application;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Platform-control-plane TOTP secret generation and AES-256-GCM protection.
 *
 * Keys are injected from deployment secret management, never loaded from the
 * database. Ciphertext is bound to the operator public ID, purpose and key
 * version so it cannot be moved to another operator or credential domain.
 */
public final class PlatformMfaSecretCryptography {
    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int SECRET_BYTES = 20;
    private static final int MAX_SECRET_BYTES = 64;
    private static final byte[] PURPOSE = "ZIRO_PLATFORM_OPERATOR_TOTP_V1"
            .getBytes(StandardCharsets.US_ASCII);
    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private final PlatformMfaKeyRing keyRing;
    private final SecureRandom random;

    public PlatformMfaSecretCryptography(PlatformMfaKeyRing keyRing) {
        this(keyRing, new SecureRandom());
    }

    PlatformMfaSecretCryptography(PlatformMfaKeyRing keyRing, SecureRandom random) {
        this.keyRing = Objects.requireNonNull(keyRing, "keyRing must not be null");
        this.random = Objects.requireNonNull(random, "random must not be null");
    }

    public byte[] generateSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        random.nextBytes(secret);
        return secret;
    }

    public EncryptedSecret encrypt(UUID operatorPublicId, byte[] secret) {
        Objects.requireNonNull(operatorPublicId, "operatorPublicId must not be null");
        requireSecret(secret);
        int version = keyRing.activeKeyVersion();
        byte[] key = keyRing.keyFor(version);
        byte[] nonce = new byte[NONCE_BYTES];
        byte[] plaintext = secret.clone();
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(operatorPublicId, version));
            return new EncryptedSecret(version, nonce, cipher.doFinal(plaintext));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Unable to encrypt platform MFA secret", failure);
        } finally {
            Arrays.fill(key, (byte) 0);
            Arrays.fill(nonce, (byte) 0);
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    public byte[] decrypt(UUID operatorPublicId, EncryptedSecret encrypted) {
        Objects.requireNonNull(operatorPublicId, "operatorPublicId must not be null");
        Objects.requireNonNull(encrypted, "encrypted must not be null");
        byte[] key = keyRing.keyFor(encrypted.keyVersion());
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, encrypted.nonce()));
            cipher.updateAAD(associatedData(operatorPublicId, encrypted.keyVersion()));
            byte[] secret = cipher.doFinal(encrypted.ciphertext());
            requireSecret(secret);
            return secret;
        } catch (AEADBadTagException authenticationFailure) {
            throw new IllegalArgumentException("Platform MFA secret authentication failed");
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Unable to decrypt platform MFA secret", failure);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public String encodeBase32(byte[] secret) {
        requireSecret(secret);
        StringBuilder encoded = new StringBuilder((secret.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (byte value : secret) {
            buffer = (buffer << 8) | (value & 0xff);
            bits += 8;
            while (bits >= 5) {
                encoded.append(BASE32[(buffer >>> (bits - 5)) & 31]);
                bits -= 5;
            }
        }
        if (bits > 0) encoded.append(BASE32[(buffer << (5 - bits)) & 31]);
        return encoded.toString();
    }

    public String provisioningUri(byte[] secret, String accountName, String issuer) {
        Objects.requireNonNull(accountName, "accountName must not be null");
        Objects.requireNonNull(issuer, "issuer must not be null");
        requireSecret(secret);
        if (accountName.isBlank() || issuer.isBlank()
                || accountName.length() > 254 || issuer.length() > 64) {
            throw new IllegalArgumentException("Platform MFA provisioning labels are invalid");
        }
        String encodedIssuer = urlEncode(issuer);
        return "otpauth://totp/" + encodedIssuer + ":" + urlEncode(accountName)
                + "?secret=" + encodeBase32(secret)
                + "&issuer=" + encodedIssuer + "&algorithm=SHA1&digits=6&period=30";
    }

    private static void requireSecret(byte[] secret) {
        Objects.requireNonNull(secret, "secret must not be null");
        if (secret.length < SECRET_BYTES || secret.length > MAX_SECRET_BYTES) {
            throw new IllegalArgumentException("Platform TOTP secret must contain between 20 and 64 bytes");
        }
    }

    private static byte[] associatedData(UUID operatorPublicId, int keyVersion) {
        return ByteBuffer.allocate(PURPOSE.length + 16 + Integer.BYTES)
                .put(PURPOSE)
                .putLong(operatorPublicId.getMostSignificantBits())
                .putLong(operatorPublicId.getLeastSignificantBits())
                .putInt(keyVersion)
                .array();
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public record EncryptedSecret(int keyVersion, byte[] nonce, byte[] ciphertext) {
        public EncryptedSecret {
            if (keyVersion < 1 || keyVersion > 65_535) {
                throw new IllegalArgumentException("Platform MFA key version is invalid");
            }
            nonce = Objects.requireNonNull(nonce, "nonce must not be null").clone();
            ciphertext = Objects.requireNonNull(ciphertext, "ciphertext must not be null").clone();
            if (nonce.length != NONCE_BYTES || ciphertext.length < SECRET_BYTES + 16
                    || ciphertext.length > MAX_SECRET_BYTES + 16) {
                throw new IllegalArgumentException("Encrypted platform MFA secret dimensions are invalid");
            }
        }
        @Override public byte[] nonce() { return nonce.clone(); }
        @Override public byte[] ciphertext() { return ciphertext.clone(); }
    }
}
