package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.config;

import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaFactorLifecycleAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaReplayProtectionAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaStepUpChallengeStorageAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaStepUpProofStorageAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

class WmsTenantMfaFactorPersistenceConfigurationTest {

    private final WmsTenantMfaFactorPersistenceConfiguration configuration =
            new WmsTenantMfaFactorPersistenceConfiguration();

    @Test
    void composesFactorLifecycleAdapter() {
        assertInstanceOf(MySqlWmsTenantMfaFactorLifecycleAdapter.class,
                configuration.wmsTenantMfaFactorLifecyclePort(
                        mock(JdbcTemplate.class), mock(PlatformTransactionManager.class)));
    }

    @Test
    void composesReplayProtectionAdapter() {
        assertInstanceOf(MySqlWmsTenantMfaReplayProtectionAdapter.class,
                configuration.wmsTenantMfaReplayProtectionPort(mock(JdbcTemplate.class)));
    }

    @Test
    void composesStepUpChallengeStorageAdapter() {
        assertInstanceOf(MySqlWmsTenantMfaStepUpChallengeStorageAdapter.class,
                configuration.wmsTenantMfaStepUpChallengeStoragePort(mock(JdbcTemplate.class)));
    }

    @Test
    void composesStepUpProofStorageAdapter() {
        assertInstanceOf(MySqlWmsTenantMfaStepUpProofStorageAdapter.class,
                configuration.wmsTenantMfaStepUpProofStoragePort(mock(JdbcTemplate.class)));
    }
}
