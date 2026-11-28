package com.zirocraft.zirologistics.wms.platform.identity.application;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlatformOwnerBootstrapTokenServiceTest {
    private static byte[] key(int value) {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) value);
        return key;
    }

    @Test
    void issuesHighEntropyUrlSafeTokenAndOnlyExposesDigestForPersistence() {
        var service = new PlatformOwnerBootstrapTokenService(1, Map.of(1, key(1)));
        var issued = service.issue();

        assertEquals(43, issued.rawToken().length());
        assertTrue(issued.rawToken().matches("[A-Za-z0-9_-]{43}"));
        assertEquals(32, issued.digest().length);
        assertEquals(1, issued.keyVersion());
        assertTrue(service.matches(issued.rawToken(), issued.digest(), issued.keyVersion()));
        assertFalse(Arrays.equals(issued.rawToken().getBytes(), issued.digest()));
        assertFalse(issued.toString().contains(issued.rawToken()));
        assertFalse(issued.toString().contains(Arrays.toString(issued.digest())));
    }

    @Test
    void rejectsMalformedChangedAndWrongVersionTokens() {
        var service = new PlatformOwnerBootstrapTokenService(1, Map.of(1, key(2)));
        var issued = service.issue();
        char replacement = issued.rawToken().charAt(0) == 'A' ? 'B' : 'A';
        String changed = replacement + issued.rawToken().substring(1);

        assertFalse(service.matches(changed, issued.digest(), 1));
        assertFalse(service.matches("not-a-token", issued.digest(), 1));
        assertFalse(service.matches(null, issued.digest(), 1));
        assertFalse(service.matches(issued.rawToken(), new byte[31], 1));
        assertFalse(service.matches(issued.rawToken(), issued.digest(), 2));
    }

    @Test
    void supportsRetainedDigestKeyVersionsAfterRotation() {
        byte[] oldKey = key(3);
        byte[] newKey = key(4);
        var oldService = new PlatformOwnerBootstrapTokenService(1, Map.of(1, oldKey));
        var oldToken = oldService.issue();

        var rotated = new PlatformOwnerBootstrapTokenService(2, Map.of(1, oldKey, 2, newKey));
        assertTrue(rotated.matches(oldToken.rawToken(), oldToken.digest(), oldToken.keyVersion()));
        var newToken = rotated.issue();
        assertEquals(2, newToken.keyVersion());
        assertTrue(rotated.matches(newToken.rawToken(), newToken.digest(), 2));
    }

    @Test
    void doesNotAcceptTokensWhenTheirDigestKeyHasBeenRetired() {
        var issuer = new PlatformOwnerBootstrapTokenService(1, Map.of(1, key(5)));
        var issued = issuer.issue();
        var retired = new PlatformOwnerBootstrapTokenService(2, Map.of(2, key(6)));

        assertFalse(retired.matches(issued.rawToken(), issued.digest(), issued.keyVersion()));
    }

    @Test
    void createsIndependentTokensAndDefensivelyCopiesDigest() {
        var service = new PlatformOwnerBootstrapTokenService(1, Map.of(1, key(7)));
        var first = service.issue();
        var second = service.issue();
        assertNotEquals(first.rawToken(), second.rawToken());

        byte[] exposed = first.digest();
        Arrays.fill(exposed, (byte) 0);
        assertTrue(service.matches(first.rawToken(), first.digest(), 1));
    }

    @Test
    void rejectsWeakOrInvalidKeyRings() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformOwnerBootstrapTokenService(1, Map.of(1, new byte[31])));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformOwnerBootstrapTokenService(2, Map.of(1, key(1))));
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformOwnerBootstrapTokenService(0, Map.of(1, key(1))));
    }
}
