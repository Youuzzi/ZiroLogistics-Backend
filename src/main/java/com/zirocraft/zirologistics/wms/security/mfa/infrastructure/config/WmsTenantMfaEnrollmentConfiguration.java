package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.config;

import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaEnrollmentService;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaFactorLifecyclePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReauthenticationService;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReauthenticationThrottleService;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRecoveryCodeHasher;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRecoveryCodeStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaRuntimeConfiguration;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantTotpService;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaRecoveryCodeStorageAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/**
 * Opt-in composition for tenant TOTP enrollment orchestration.
 * No HTTP endpoint is registered and no MFA default is changed here.
 */
@Configuration(proxyBeanMethods = false)
@Profile("wms")
@ConditionalOnProperty(prefix = "wms.security.tenant-mfa", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "wms.security.tenant-mfa.reauthentication", name = "enabled", havingValue = "true")
public class WmsTenantMfaEnrollmentConfiguration {

    @Bean
    WmsTenantMfaRecoveryCodeStoragePort wmsTenantMfaRecoveryCodeStoragePort(
            JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        return new MySqlWmsTenantMfaRecoveryCodeStorageAdapter(jdbcTemplate, transactionManager);
    }

    @Bean
    WmsTenantMfaRecoveryCodeHasher wmsTenantMfaRecoveryCodeHasher(
            @Value("${WMS_TENANT_MFA_RECOVERY_DIGEST_KEY_VERSION:}") String keyVersion,
            @Value("${WMS_TENANT_MFA_RECOVERY_DIGEST_KEY_BASE64:}") String encodedKey) {
        if (keyVersion == null || keyVersion.isBlank() || encodedKey == null || encodedKey.isBlank()) {
            throw new IllegalStateException(
                    "WMS tenant MFA recovery digest key version and key must be configured when enrollment is enabled");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException invalidKey) {
            throw new IllegalStateException("WMS tenant MFA recovery digest key must be valid Base64", invalidKey);
        }
        try {
            return new WmsTenantMfaRecoveryCodeHasher(keyVersion, Map.of(keyVersion, key));
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    @Bean
    WmsTenantMfaEnrollmentService wmsTenantMfaEnrollmentService(
            WmsTenantMfaFactorLifecyclePort factors,
            WmsTenantMfaReauthenticationService reauthentication,
            WmsTenantTotpService totp,
            WmsTenantMfaRecoveryCodeStoragePort recoveryStorage,
            WmsTenantMfaRecoveryCodeHasher recoveryHasher,
            WmsTenantMfaReauthenticationThrottleService throttle,
            PlatformTransactionManager transactionManager) {
        return new WmsTenantMfaEnrollmentService(
                factors, reauthentication, totp, recoveryStorage, recoveryHasher, throttle,
                transactionManager, Clock.systemUTC(), new SecureRandom());
    }
}
