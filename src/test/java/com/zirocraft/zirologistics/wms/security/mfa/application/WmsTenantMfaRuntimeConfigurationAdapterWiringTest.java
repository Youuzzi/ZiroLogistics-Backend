package com.zirocraft.zirologistics.wms.security.mfa.application;

import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaFactorLifecycleAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaReplayProtectionAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

class WmsTenantMfaRuntimeConfigurationAdapterWiringTest {

    private final WmsTenantMfaRuntimeConfiguration configuration =
            new WmsTenantMfaRuntimeConfiguration();

    @Test
    void composesFactorLifecycleAdapterWhenTenantMfaRuntimeIsEnabled() {
        assertInstanceOf(MySqlWmsTenantMfaFactorLifecycleAdapter.class,
                configuration.wmsTenantMfaFactorLifecyclePort(
                        mock(JdbcTemplate.class), mock(PlatformTransactionManager.class)));
    }

    @Test
    void composesReplayProtectionAdapterWhenTenantMfaRuntimeIsEnabled() {
        assertInstanceOf(MySqlWmsTenantMfaReplayProtectionAdapter.class,
                configuration.wmsTenantMfaReplayProtectionPort(mock(JdbcTemplate.class)));
    }
}
