package com.zirocraft.zirologistics.wms.platform.identity.application;

import com.zirocraft.zirologistics.wms.security.throttling.application.WmsThrottleKeyHasher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlatformLoginThrottleKeyHasherTest {

    @Test
    void platformKeysAreDomainSeparatedFromTenantWmsThrottleKeys() {
        byte[] secret = new byte[32];
        java.util.Arrays.fill(secret, (byte) 7);
        PlatformLoginThrottleKeyHasher platform = new PlatformLoginThrottleKeyHasher(3, secret);
        WmsThrottleKeyHasher tenant = new WmsThrottleKeyHasher(3, secret);

        assertNotEquals(
                tenant.hashAccountEmail("ops@example.test").digestHex(),
                platform.hashAccountEmail("ops@example.test").digestHex());
        assertNotEquals(
                tenant.hashSourceAddress("192.0.2.10").digestHex(),
                platform.hashSourceAddress("192.0.2.10").digestHex());
    }

    @Test
    void canonicalizesEmailAndNumericSourceAddress() {
        byte[] secret = new byte[32];
        PlatformLoginThrottleKeyHasher hasher = new PlatformLoginThrottleKeyHasher(1, secret);

        assertEquals(hasher.hashAccountEmail(" OPS@Example.com ").digestHex(),
                hasher.hashAccountEmail("ops@example.com").digestHex());
        assertEquals(hasher.hashSourceAddress("192.0.2.10").digestHex(),
                hasher.hashSourceAddress("192.0.2.10").digestHex());
    }

    @Test
    void rejectsNonNumericSourceAddresses() {
        PlatformLoginThrottleKeyHasher hasher = new PlatformLoginThrottleKeyHasher(1, new byte[32]);

        assertThrows(IllegalArgumentException.class, () -> hasher.hashSourceAddress("login.example.com"));
        assertThrows(IllegalArgumentException.class, () -> hasher.hashSourceAddress("192.0.2.999"));
        assertThrows(IllegalArgumentException.class, () -> hasher.hashSourceAddress("[2001:db8::1]"));
    }

    @Test
    void requiresDedicatedStrongKeyMaterial() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlatformLoginThrottleKeyHasher(1, new byte[31]));
    }
}
