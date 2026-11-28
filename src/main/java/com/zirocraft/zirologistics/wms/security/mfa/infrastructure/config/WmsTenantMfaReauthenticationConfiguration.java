package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.config;

import com.zirocraft.zirologistics.wms.authorization.application.WmsMembershipAccessService;
import com.zirocraft.zirologistics.wms.identity.infrastructure.persistence.UserRepository;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReauthenticationGrantStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReauthenticationService;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaReauthenticationThrottleService;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaThrottleKeyHasher;
import com.zirocraft.zirologistics.wms.security.mfa.application.WmsTenantMfaThrottleStoragePort;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaThrottleStorageAdapter;
import com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence.MySqlWmsTenantMfaReauthenticationGrantStorageAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.PlatformTransactionManager;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;

/**
 * Opt-in composition for tenant password reauthentication.
 * Disabled by default; it does not expose HTTP routes or enable tenant MFA.
 */
@Configuration(proxyBeanMethods = false)
@Profile("wms")
@ConditionalOnProperty(
        prefix = "wms.security.tenant-mfa",
        name = "enabled",
        havingValue = "true")
@ConditionalOnProperty(
        prefix = "wms.security.tenant-mfa.reauthentication",
        name = "enabled",
        havingValue = "true")
public class WmsTenantMfaReauthenticationConfiguration {

    @Bean
    WmsTenantMfaReauthenticationGrantStoragePort wmsTenantMfaReauthenticationGrantStoragePort(
            JdbcTemplate jdbcTemplate) {
        return new MySqlWmsTenantMfaReauthenticationGrantStorageAdapter(jdbcTemplate);
    }

    @Bean
    WmsTenantMfaThrottleStoragePort wmsTenantMfaThrottleStoragePort(
            JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        return new MySqlWmsTenantMfaThrottleStorageAdapter(jdbcTemplate, transactionManager);
    }

    @Bean
    WmsTenantMfaReauthenticationThrottleService wmsTenantMfaReauthenticationThrottleService(
            WmsTenantMfaThrottleStoragePort throttleStorage,
            @Value("${WMS_TENANT_MFA_THROTTLE_KEY_BASE64:}") String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            throw new IllegalStateException("WMS_TENANT_MFA_THROTTLE_KEY_BASE64 must be configured when tenant MFA is enabled");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException invalidKey) {
            throw new IllegalStateException("WMS tenant MFA throttle key must be valid Base64", invalidKey);
        }
        try {
            return new WmsTenantMfaReauthenticationThrottleService(
                    throttleStorage, new WmsTenantMfaThrottleKeyHasher(1, key), Clock.systemUTC());
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    @Bean
    WmsTenantMfaReauthenticationService wmsTenantMfaReauthenticationService(
            UserRepository userRepository,
            WmsMembershipAccessService membershipAccessService,
            @Qualifier("wmsPasswordEncoder") PasswordEncoder passwordEncoder,
            WmsTenantMfaReauthenticationGrantStoragePort grantStorage,
            WmsTenantMfaReauthenticationThrottleService throttleService,
            PlatformTransactionManager transactionManager) {
        return new WmsTenantMfaReauthenticationService(
                userRepository, membershipAccessService, passwordEncoder, grantStorage, throttleService,
                transactionManager, Clock.systemUTC(), new SecureRandom());
    }
}
