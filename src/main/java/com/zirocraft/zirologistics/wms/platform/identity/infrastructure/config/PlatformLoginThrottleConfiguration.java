package com.zirocraft.zirologistics.wms.platform.identity.infrastructure.config;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottleKeyHasher;
import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformLoginThrottlePort;
import com.zirocraft.zirologistics.wms.platform.identity.infrastructure.persistence.MySqlPlatformLoginThrottleAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;

/** Opt-in composition for the isolated platform login throttle adapter. */
@Configuration(proxyBeanMethods = false)
@Profile("wms")
@ConditionalOnProperty(prefix = "platform.security.login-throttle", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(PlatformLoginThrottleProperties.class)
public class PlatformLoginThrottleConfiguration {

    @Bean
    PlatformLoginThrottlePort platformLoginThrottlePort(
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            PlatformLoginThrottleProperties properties) {
        String encoded = properties.getHmacKeyBase64();
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException("Platform login throttle HMAC key must be configured");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException invalidKey) {
            throw new IllegalStateException("Platform login throttle HMAC key must be valid Base64", invalidKey);
        }
        try {
            PlatformLoginThrottleKeyHasher hasher =
                    new PlatformLoginThrottleKeyHasher(properties.getHmacKeyVersion(), key);
            return new MySqlPlatformLoginThrottleAdapter(
                    jdbc, transactionManager, hasher,
                    properties.getSourceWindow(), properties.getSourceMaximumRequests(),
                    properties.getAccountFailureWindow(), properties.getAccountFailureThreshold(),
                    properties.getAccountCooldown(), Clock.systemUTC());
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }
}
