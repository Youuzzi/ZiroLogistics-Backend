package com.zirocraft.zirologistics.wms.security.mfa.application;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WmsTenantMfaRecoveryCodeHasherTest {
    private static final String CODE = "0123456789ABCDEF0123456789ABCDEF";

    @Test
    void hashes128BitHexRecoveryCodeAndNormalizesGroupingAndCase() {
        WmsTenantMfaRecoveryCodeHasher hasher = new WmsTenantMfaRecoveryCodeHasher(
                "v1", Map.of("v1", new byte[32]));

        var plain = hasher.digestForLookup(CODE);
        var grouped = hasher.digestForLookup("01234567-89abcdef-01234567-89abcdef");

        assertEquals("v1", plain.keyVersion());
        assertArrayEquals(plain.digest(), grouped.digest());
        assertEquals(64, plain.digestHex().length());
    }

    @Test
    void rejectsCodesWithInsufficientEntropyOrInvalidCharacters() {
        WmsTenantMfaRecoveryCodeHasher hasher = new WmsTenantMfaRecoveryCodeHasher(
                "v1", Map.of("v1", new byte[32]));

        assertThrows(IllegalArgumentException.class, () -> hasher.digestForLookup("0123456789ABCDEF"));
        assertThrows(IllegalArgumentException.class,
                () -> hasher.digestForLookup("0123456789ABCDEF0123456789ABCDEG"));
        assertThrows(IllegalArgumentException.class,
                () -> hasher.digestForLookup("0123456789ABCDEF0123456789ABCDEF!"));
        assertThrows(IllegalArgumentException.class, () -> hasher.digestForLookup(null));
    }

    @Test
    void supportsRetainedKeyVersionsWithoutExposingKeyMaterial() {
        byte[] oldKey = new byte[32];
        byte[] activeKey = new byte[32];
        Arrays.fill(oldKey, (byte) 1);
        Arrays.fill(activeKey, (byte) 2);
        WmsTenantMfaRecoveryCodeHasher hasher = new WmsTenantMfaRecoveryCodeHasher(
                "v2", Map.of("v1", oldKey, "v2", activeKey));

        assertEquals(Set.of("v1", "v2"), hasher.availableKeyVersions());
        assertEquals("v2", hasher.digestForLookup(CODE).keyVersion());
        assertEquals("v1", hasher.digest("v1", CODE).keyVersion());
        assertNotEquals(hasher.digest("v1", CODE).digestHex(), hasher.digest("v2", CODE).digestHex());
        assertThrows(IllegalArgumentException.class, () -> hasher.digest("retired", CODE));
    }

    @Test
    void defensivelyCopiesKeyMaterialAndDigestBytes() {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 9);
        WmsTenantMfaRecoveryCodeHasher hasher = new WmsTenantMfaRecoveryCodeHasher("v1", Map.of("v1", key));
        Arrays.fill(key, (byte) 0);

        var digest = hasher.digestForLookup(CODE);
        byte[] exposed = digest.digest();
        Arrays.fill(exposed, (byte) 0);
        assertNotEquals("00".repeat(32), digest.digestHex());
    }

    @Test
    void rejectsMissingActiveKeyAndWeakKeyMaterial() {
        assertThrows(IllegalArgumentException.class,
                () -> new WmsTenantMfaRecoveryCodeHasher("missing", Map.of("v1", new byte[32])));
        assertThrows(IllegalArgumentException.class,
                () -> new WmsTenantMfaRecoveryCodeHasher("v1", Map.of("v1", new byte[31])));
    }
}
