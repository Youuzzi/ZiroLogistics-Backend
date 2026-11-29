package com.zirocraft.zirologistics.wms.platform.tenancy.application;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleAction;
import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleRejectedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Transactional
class PlatformTenantLifecycleApplicationServiceMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_platform_lifecycle")
            .withUsername("platform_lifecycle")
            .withPassword("platform_lifecycle");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private PlatformTenantLifecycleApplicationService lifecycle;
    @Autowired private JdbcTemplate jdbc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void lifecycleReplayIsIdempotentAndConflictingOperationReferenceIsRejected() {
        String operator = operatorWithPermissions("PLATFORM_TENANT_SUSPEND", "PLATFORM_TENANT_REACTIVATE");
        String tenant = tenant("LIFECYCLE_REPLAY");
        authenticate(operator);
        String operationRef = uuid();
        var suspend = new PlatformTenantLifecycleRequest(
                WmsTenantLifecycleAction.SUSPEND, tenant,
                "Verified operational reason for suspension", operationRef, null);

        var first = lifecycle.transition(suspend);
        var replay = lifecycle.transition(suspend);

        assertEquals("SUSPENDED", first.currentStatus());
        assertFalse(first.alreadyApplied());
        assertTrue(replay.alreadyApplied());
        assertEquals("SUSPENDED", jdbc.queryForObject(
                "SELECT status FROM tenants WHERE public_id = ?", String.class, tenant));
        assertEquals(1L, count("SELECT COUNT(*) FROM tenant_audit_events WHERE operation_ref = ?", operationRef));
        assertEquals(1L, count("SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref = ?", operationRef));

        assertThrows(WmsTenantLifecycleRejectedException.class,
                () -> lifecycle.transition(new PlatformTenantLifecycleRequest(
                        WmsTenantLifecycleAction.REACTIVATE, tenant,
                        "Verified reason for tenant reactivation", operationRef, null)));

        assertEquals("SUSPENDED", jdbc.queryForObject(
                "SELECT status FROM tenants WHERE public_id = ?", String.class, tenant));
        assertEquals(1L, count("SELECT COUNT(*) FROM tenant_audit_events WHERE operation_ref = ?", operationRef));
        assertEquals(1L, count("SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref = ?", operationRef));
    }

    @Test
    void missingPersistedPermissionCannotChangeTenantLifecycle() {
        String operator = operatorWithPermissions();
        String tenant = tenant("LIFECYCLE_DENIED");
        authenticate(operator);

        assertThrows(PlatformTenantLifecycleAccessDeniedException.class,
                () -> lifecycle.transition(new PlatformTenantLifecycleRequest(
                        WmsTenantLifecycleAction.SUSPEND, tenant,
                        "Verified operational reason for suspension", uuid(), null)));

        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM tenants WHERE public_id = ?", String.class, tenant));
        assertEquals(0L, count("SELECT COUNT(*) FROM tenant_audit_events WHERE subject_public_id = ?", tenant));
        assertEquals(0L, count("SELECT COUNT(*) FROM platform_audit_events WHERE subject_public_id = ?", tenant));
    }

    private String operatorWithPermissions(String... permissionCodes) {
        String publicId = uuid();
        jdbc.update("""
                INSERT INTO platform_operators
                  (public_id, email, password_hash, full_name, status, email_verified_at)
                VALUES (?, ?, 'not-a-real-hash', 'Lifecycle Test Operator', 'ACTIVE', UTC_TIMESTAMP(6))
                """, publicId, "lifecycle-" + uuid() + "@example.test");
        if (permissionCodes.length > 0) {
            String roleCode = "PLATFORM_LIFECYCLE_TEST_" + uuid().replace("-", "").substring(0, 12);
            jdbc.update("""
                    INSERT INTO platform_roles (public_id, role_code, role_name, description, is_system_role, status)
                    VALUES (?, ?, 'Lifecycle Test Role', 'Integration-only least privilege role', 0, 'ACTIVE')
                    """, uuid(), roleCode);
            Long operatorId = jdbc.queryForObject(
                    "SELECT id FROM platform_operators WHERE public_id = ?", Long.class, publicId);
            Long roleId = jdbc.queryForObject(
                    "SELECT id FROM platform_roles WHERE role_code = ?", Long.class, roleCode);
            for (String permissionCode : permissionCodes) {
                Long permissionId = jdbc.queryForObject(
                        "SELECT id FROM platform_permissions WHERE permission_code = ?", Long.class, permissionCode);
                jdbc.update("INSERT INTO platform_role_permissions (role_id, permission_id) VALUES (?, ?)",
                        roleId, permissionId);
            }
            jdbc.update("""
                    INSERT INTO platform_operator_roles (operator_id, role_id, assigned_at)
                    VALUES (?, ?, UTC_TIMESTAMP(6))
                    """, operatorId, roleId);
        }
        return publicId;
    }

    private String tenant(String prefix) {
        String publicId = uuid();
        String code = prefix + "_" + uuid().replace("-", "").substring(0, 10);
        jdbc.update("""
                INSERT INTO tenants
                  (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, ?, ?, ?, 'ACTIVE', 'Asia/Jakarta', 'IDR')
                """, publicId, code, code + " Legal", code + " Display");
        return publicId;
    }

    private void authenticate(String operatorPublicId) {
        PlatformAuthenticatedPrincipal principal =
                new PlatformAuthenticatedPrincipal(operatorPublicId, Instant.now());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private long count(String sql, Object... args) {
        Long result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0L : result;
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}
