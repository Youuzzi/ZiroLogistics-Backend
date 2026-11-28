package com.zirocraft.zirologistics.wms.platform.bootstrap;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
class PlatformOwnerBootstrapStateMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_platform_owner_bootstrap_state_test")
            .withUsername("platform_owner_bootstrap_test")
            .withPassword("platform_owner_bootstrap_test");

    @DynamicPropertySource
    static void configureWmsDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void resetSingleton() {
        jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='NOT_STARTED', enrollment_email=NULL, enrollment_full_name=NULL,
                       token_digest=NULL, digest_key_version=NULL, token_expires_at=NULL,
                       enrollment_started_at=NULL, completed_at=NULL, completed_operator_id=NULL,
                       version=version+1, updated_at=UTC_TIMESTAMP(6)
                 WHERE id=1
                """);
    }

    @Test
    void migrationCreatesExactlyOneUnstartedBootstrapState() {
        assertEquals(1, count("SELECT COUNT(*) FROM platform_owner_bootstrap_state"));
        assertEquals("NOT_STARTED", currentStatus());
        assertEquals(0, count("""
                SELECT COUNT(*) FROM platform_owner_bootstrap_state
                 WHERE enrollment_email IS NOT NULL OR enrollment_full_name IS NOT NULL
                    OR token_digest IS NOT NULL OR digest_key_version IS NOT NULL
                    OR token_expires_at IS NOT NULL OR enrollment_started_at IS NOT NULL
                    OR completed_at IS NOT NULL OR completed_operator_id IS NOT NULL
                """));
    }

    @Test
    void rejectsPendingEnrollmentWithoutAllTokenAndIdentityFields() {
        assertThrows(DataAccessException.class, () -> jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='ENROLLMENT_PENDING', enrollment_email='owner@example.test'
                 WHERE id=1
                """));
        assertEquals("NOT_STARTED", currentStatus());
        assertNull(jdbc.queryForObject(
                "SELECT token_digest FROM platform_owner_bootstrap_state WHERE id=1", byte[].class));
    }

    @Test
    void acceptsPendingEnrollmentOnlyWithDigestVersionExpiryAndStartTime() {
        byte[] digest = new byte[32];
        digest[0] = 7;
        jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='ENROLLMENT_PENDING', enrollment_email='owner@example.test',
                       enrollment_full_name='Initial Platform Owner', token_digest=?,
                       digest_key_version=1,
                       token_expires_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 15 MINUTE),
                       enrollment_started_at=UTC_TIMESTAMP(6), version=version+1
                 WHERE id=1
                """, digest);

        assertEquals("ENROLLMENT_PENDING", currentStatus());
        assertArrayEquals(digest, jdbc.queryForObject(
                "SELECT token_digest FROM platform_owner_bootstrap_state WHERE id=1", byte[].class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT digest_key_version FROM platform_owner_bootstrap_state WHERE id=1", Integer.class));
    }

    @Test
    void rejectsCompletedStateWhileBearerTokenDigestOrExpiryRemains() {
        byte[] digest = new byte[32];
        digest[0] = 9;
        jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='ENROLLMENT_PENDING', enrollment_email='owner@example.test',
                       enrollment_full_name='Initial Platform Owner', token_digest=?,
                       digest_key_version=1,
                       token_expires_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 15 MINUTE),
                       enrollment_started_at=UTC_TIMESTAMP(6)
                 WHERE id=1
                """, digest);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='COMPLETED', completed_at=UTC_TIMESTAMP(6),
                       completed_operator_id=999999
                 WHERE id=1
                """));
        assertEquals("ENROLLMENT_PENDING", currentStatus());
        assertArrayEquals(digest, jdbc.queryForObject(
                "SELECT token_digest FROM platform_owner_bootstrap_state WHERE id=1", byte[].class));
    }

    @Test
    void rejectsSecondSingletonAndInvalidStatus() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO platform_owner_bootstrap_state (id, status, created_at, updated_at)
                VALUES (2, 'NOT_STARTED', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                """));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                UPDATE platform_owner_bootstrap_state SET status='ACTIVE' WHERE id=1
                """));
        assertEquals("NOT_STARTED", currentStatus());
    }

    @Test
    void completedStateRequiresExistingOperatorAndErasesOneTimeTokenMaterial() {
        String publicId = UUID.randomUUID().toString();
        String email = "platform-owner-" + UUID.randomUUID() + "@example.test";
        jdbc.update("""
                INSERT INTO platform_operators (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, '$argon2id$test-only-placeholder', 'Initial Platform Owner', 'INVITED')
                """, publicId, email);
        Long operatorId = jdbc.queryForObject(
                "SELECT id FROM platform_operators WHERE public_id=?", Long.class, publicId);

        jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='ENROLLMENT_PENDING', enrollment_email=?,
                       enrollment_full_name='Initial Platform Owner', token_digest=?,
                       digest_key_version=1,
                       token_expires_at=DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 15 MINUTE),
                       enrollment_started_at=UTC_TIMESTAMP(6)
                 WHERE id=1
                """, email, new byte[32]);

        jdbc.update("""
                UPDATE platform_owner_bootstrap_state
                   SET status='COMPLETED', token_digest=NULL, digest_key_version=NULL,
                       token_expires_at=NULL, completed_at=UTC_TIMESTAMP(6),
                       completed_operator_id=?, version=version+1
                 WHERE id=1
                """, operatorId);

        assertEquals("COMPLETED", currentStatus());
        assertNull(jdbc.queryForObject(
                "SELECT token_digest FROM platform_owner_bootstrap_state WHERE id=1", byte[].class));
        assertNull(jdbc.queryForObject(
                "SELECT digest_key_version FROM platform_owner_bootstrap_state WHERE id=1", Integer.class));
        assertNull(jdbc.queryForObject(
                "SELECT token_expires_at FROM platform_owner_bootstrap_state WHERE id=1",
                java.time.LocalDateTime.class));
        assertEquals(operatorId, jdbc.queryForObject(
                "SELECT completed_operator_id FROM platform_owner_bootstrap_state WHERE id=1", Long.class));
    }

    private String currentStatus() {
        return jdbc.queryForObject(
                "SELECT status FROM platform_owner_bootstrap_state WHERE id=1", String.class);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
