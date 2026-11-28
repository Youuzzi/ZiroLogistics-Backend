package com.zirocraft.zirologistics.wms.platform.identity.application;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class PlatformTotpVerifierTest {
    private final PlatformTotpVerifier verifier = new PlatformTotpVerifier();

    @Test
    void verifiesRfc6238Sha1VectorAtUnixSecond59() {
        byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        // RFC 6238 test vector: 8-digit SHA-1 value 94287082; six-digit profile is 287082.
        assertEquals(OptionalLong.of(1), verifier.verify(secret, "287082", 59));
    }

    @Test
    void acceptsOnlyConfiguredAdjacentTimeStepsAndReturnsMatchedStep() throws Exception {
        byte[] secret = "01234567890123456789".getBytes(StandardCharsets.US_ASCII);
        String previous = code(secret, 9);
        assertEquals(OptionalLong.of(9), verifier.verify(secret, previous, 300));
        assertTrue(verifier.verify(secret, previous, 300 + 30).isEmpty());
    }

    @Test
    void rejectsMalformedCodesAndWeakSecrets() {
        byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        assertTrue(verifier.verify(secret, "12 456", 59).isEmpty());
        assertTrue(verifier.verify(secret, "１２３４５６", 59).isEmpty());
        assertTrue(verifier.verify(secret, "123456", -1).isEmpty());
        assertTrue(verifier.verify(new byte[19], "123456", 59).isEmpty());
        assertTrue(verifier.verify(secret, null, 59).isEmpty());
    }

    @Test
    void rejectsCodesOutsideTheConfiguredWindow() throws Exception {
        byte[] secret = "01234567890123456789".getBytes(StandardCharsets.US_ASCII);
        assertTrue(verifier.verify(secret, code(secret, 10), 12 * 30L).isEmpty());
    }

    private static String code(byte[] secret, long step) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(secret, "HmacSHA1"));
        byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
        int offset = hash[hash.length - 1] & 0x0f;
        int binary = ((hash[offset] & 0x7f) << 24)
                | ((hash[offset + 1] & 0xff) << 16)
                | ((hash[offset + 2] & 0xff) << 8)
                | (hash[offset + 3] & 0xff);
        return String.format(java.util.Locale.ROOT, "%06d", binary % 1_000_000);
    }
}
