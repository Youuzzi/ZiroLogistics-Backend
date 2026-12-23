package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.config;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaFactorLifecyclePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReplayProtectionPort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpChallengeStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaStepUpProofStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaFactorLifecycleAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaReplayProtectionAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaStepUpChallengeStorageAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaStepUpProofStorageAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Opt-in persistence adapters for tenant MFA factor enrollment and replay protection.
 * MFA remains disabled unless the deployment explicitly enables the tenant-MFA feature.
 */
@Configuration(proxyBeanMethods = false)
@Profile("wms")
@ConditionalOnProperty(prefix = "wms.security.tenant-mfa", name = "enabled", havingValue = "true")
public class WmsTenantMfaFactorPersistenceConfiguration {

    @Bean
    WmsTenantMfaFactorLifecyclePort wmsTenantMfaFactorLifecyclePort(
            JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        return new MySqlWmsTenantMfaFactorLifecycleAdapter(jdbcTemplate, transactionManager);
    }

    @Bean
    WmsTenantMfaReplayProtectionPort wmsTenantMfaReplayProtectionPort(JdbcTemplate jdbcTemplate) {
        return new MySqlWmsTenantMfaReplayProtectionAdapter(jdbcTemplate);
    }

    @Bean
    WmsTenantMfaStepUpChallengeStoragePort wmsTenantMfaStepUpChallengeStoragePort(
            JdbcTemplate jdbcTemplate) {
        return new MySqlWmsTenantMfaStepUpChallengeStorageAdapter(jdbcTemplate);
    }

    @Bean
    WmsTenantMfaStepUpProofStoragePort wmsTenantMfaStepUpProofStoragePort(
            JdbcTemplate jdbcTemplate) {
        return new MySqlWmsTenantMfaStepUpProofStorageAdapter(jdbcTemplate);
    }
}
