package com.zirocraft.zirologistics.wms.platform.identity.application;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;

/** Dedicated, domain-separated HMAC identifiers for platform login throttle buckets. */
public final class PlatformLoginThrottleKeyHasher {
    private static final String ALGORITHM = "HmacSHA256";
    private static final String DOMAIN = "zirologistics:platform:login-throttle:v1";

    private final int keyVersion;
    private final SecretKeySpec key;

    public PlatformLoginThrottleKeyHasher(int keyVersion, byte[] secret) {
        if (keyVersion < 1 || keyVersion > 65_535) {
            throw new IllegalArgumentException("keyVersion must be between 1 and 65535");
        }
        Objects.requireNonNull(secret, "secret must not be null");
        if (secret.length < 32) {
            throw new IllegalArgumentException("Platform throttle HMAC secret must contain at least 32 bytes");
        }
        this.keyVersion = keyVersion;
        this.key = new SecretKeySpec(secret.clone(), ALGORITHM);
    }

    public BucketKey hashAccountEmail(String email) {
        return hash("ACCOUNT", PlatformOperatorEmailNormalizer.normalize(email));
    }

    public BucketKey hashSourceAddress(String numericAddress) {
        return hash("SOURCE", canonicalizeAddress(numericAddress));
    }

    private BucketKey hash(String type, String value) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal((DOMAIN + ":" + type + ":" + value)
                    .getBytes(StandardCharsets.UTF_8));
            return new BucketKey(type, keyVersion, digest);
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to calculate platform throttle identifier", failure);
        }
    }

    private static String canonicalizeAddress(String address) {
        if (address == null || address.isBlank() || !address.equals(address.strip())
                || address.indexOf('%') >= 0 || address.startsWith("[") || address.endsWith("]")) {
            throw new IllegalArgumentException("Source address must be a canonical numeric IP address");
        }
        try {
            InetAddress parsed;
            if (address.indexOf(':') >= 0) {
                if (!address.matches("[0-9a-fA-F:.]+")) {
                    throw new IllegalArgumentException("Source address must be a numeric IPv6 address");
                }
                parsed = InetAddress.getByName(address);
                if (!(parsed instanceof Inet6Address)) {
                    throw new IllegalArgumentException("Source address must be a numeric IPv6 address");
                }
            } else {
                String[] octets = address.split("\\.", -1);
                if (octets.length != 4) {
                    throw new IllegalArgumentException("Source address must be numeric IPv4 or IPv6");
                }
                byte[] bytes = new byte[4];
                for (int i = 0; i < octets.length; i++) {
                    if (!octets[i].matches("0|[1-9][0-9]{0,2}")) {
                        throw new IllegalArgumentException("Source address must be canonical IPv4");
                    }
                    int value = Integer.parseInt(octets[i]);
                    if (value > 255) throw new IllegalArgumentException("IPv4 octet must not exceed 255");
                    bytes[i] = (byte) value;
                }
                parsed = InetAddress.getByAddress(bytes);
            }
            return parsed.getHostAddress().toLowerCase(Locale.ROOT);
        } catch (UnknownHostException failure) {
            throw new IllegalArgumentException("Source address must be a valid numeric IP address", failure);
        }
    }

    public record BucketKey(String type, int keyVersion, byte[] digest) {
        public BucketKey {
            if (!"ACCOUNT".equals(type) && !"SOURCE".equals(type)) {
                throw new IllegalArgumentException("Unsupported platform throttle bucket type");
            }
            if (keyVersion < 1 || keyVersion > 65_535) {
                throw new IllegalArgumentException("keyVersion must be between 1 and 65535");
            }
            digest = Objects.requireNonNull(digest, "digest must not be null").clone();
            if (digest.length != 32) throw new IllegalArgumentException("Throttle digest must be 32 bytes");
        }
        @Override public byte[] digest() { return digest.clone(); }
        public String digestHex() { return HexFormat.of().formatHex(digest); }
    }
}
