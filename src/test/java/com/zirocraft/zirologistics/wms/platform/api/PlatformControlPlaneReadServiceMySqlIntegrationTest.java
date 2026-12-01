package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Transactional
class PlatformControlPlaneReadServiceMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_platform_reads")
            .withUsername("platform_reads")
            .withPassword("platform_reads");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private PlatformControlPlaneReadService reads;
    @Autowired private JdbcTemplate jdbc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void operatorInventoryUsesMaskedEmailEffectiveRolesAndBoundedStatusPagination() {
        operator("read-b@example.test", "ACTIVE");
        String operatorA = operator("read-a@example.test", "ACTIVE");
        operator("read-c@example.test", "SUSPENDED");
        grant(operatorA, "PLATFORM_OPERATOR_READ");
        authenticate(operatorA);

        Map<String, Object> page = reads.listOperators(0, 1, "ACTIVE");

        assertEquals(2L, page.get("totalElements"));
        assertEquals(2L, page.get("totalPages"));
        assertEquals(1, ((List<?>) page.get("items")).size());
        @SuppressWarnings("unchecked")
        Map<String, Object> item = (Map<String, Object>) ((List<?>) page.get("items")).getFirst();
        assertEquals("r***@example.test", item.get("maskedEmail"));
        assertFalse(item.containsKey("email"));
        assertFalse(item.containsKey("password_hash"));
        assertFalse(item.containsKey("secret_ciphertext"));
        assertTrue(((List<?>) item.get("effectiveRoles")).contains("PLATFORM_READ_TEST"));
    }

    @Test
    void tenantInventoryCountAndContentShareTheSameStatusFilter() {
        String operator = operator("tenant-read@example.test", "ACTIVE");
        grant(operator, "PLATFORM_TENANT_READ");
        authenticate(operator);
        String activeTenant = tenant("TENANT_READ_ACTIVE", "ACTIVE");
        tenant("TENANT_READ_SUSPENDED", "SUSPENDED");

        Map<String, Object> page = reads.listTenants(0, 10, "ACTIVE");

        assertEquals(1L, page.get("totalElements"));
        assertEquals(1L, page.get("totalPages"));
        @SuppressWarnings("unchecked")
        Map<String, Object> item = (Map<String, Object>) ((List<?>) page.get("items")).getFirst();
        assertEquals(activeTenant, item.get("publicId"));
        assertEquals("TENANT_READ_ACTIVE", item.get("tenantCode"));
        assertEquals("ACTIVE", item.get("status"));
        assertFalse(item.containsKey("tenant_id"));
    }

    @Test
    void missingPersistedPermissionFailsClosedBeforeReturningTenantMetadata() {
        String operator = operator("tenant-denied@example.test", "ACTIVE");
        authenticate(operator);
        tenant("TENANT_READ_DENIED", "ACTIVE");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> reads.listTenants(0, 25, null));
    }

    @Test
    void inactivePersistedOperatorIsDeniedEvenWhenPermissionAssignmentExists() {
        String operator = operator("inactive-operator@example.test", "SUSPENDED");
        grant(operator, "PLATFORM_TENANT_READ");
        authenticate(operator);
        tenant("TENANT_INACTIVE_OPERATOR_DENIED", "ACTIVE");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> reads.listTenants(0, 25, null));
    }


    @Test
    void unverifiedPersistedOperatorIsDeniedEvenWhenPermissionAssignmentExists() {
        String operator = operator("unverified-operator@example.test", "ACTIVE");
        grant(operator, "PLATFORM_TENANT_READ");
        jdbc.update("UPDATE platform_operators SET email_verified_at = NULL WHERE public_id = ?", operator);
        authenticate(operator);
        tenant("TENANT_UNVERIFIED_OPERATOR_DENIED", "ACTIVE");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> reads.listTenants(0, 25, null));
    }


    private void authenticate(String operatorPublicId) {
        PlatformAuthenticatedPrincipal principal = new PlatformAuthenticatedPrincipal(operatorPublicId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private String operator(String email, String status) {
        String publicId = uuid();
        jdbc.update("""
                INSERT INTO platform_operators
                  (public_id, email, password_hash, full_name, status, email_verified_at)
                VALUES (?, ?, 'not-a-real-hash', 'Read Test Operator', ?, UTC_TIMESTAMP(6))
                """, publicId, email, status);
        return publicId;
    }

    private void grant(String operatorPublicId, String permissionCode) {
        String roleCode = "PLATFORM_READ_TEST";
        jdbc.update("""
                INSERT INTO platform_roles (public_id, role_code, role_name, description, is_system_role, status)
                VALUES (?, ?, 'Read Test Role', 'Test-only least privilege role', 0, 'ACTIVE')
                """, uuid(), roleCode);
        Long operatorId = jdbc.queryForObject(
                "SELECT id FROM platform_operators WHERE public_id = ?", Long.class, operatorPublicId);
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM platform_roles WHERE role_code = ?", Long.class, roleCode);
        Long permissionId = jdbc.queryForObject(
                "SELECT id FROM platform_permissions WHERE permission_code = ?", Long.class, permissionCode);
        jdbc.update("""
                INSERT INTO platform_role_permissions (role_id, permission_id)
                VALUES (?, ?)
                """, roleId, permissionId);
        jdbc.update("""
                INSERT INTO platform_operator_roles (operator_id, role_id, assigned_at)
                VALUES (?, ?, UTC_TIMESTAMP(6))
                """, operatorId, roleId);
    }

    private String tenant(String code, String status) {
        String publicId = uuid();
        jdbc.update("""
                INSERT INTO tenants
                  (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, ?, ?, ?, ?, 'Asia/Jakarta', 'IDR')
                """, publicId, code, code + " Legal", code + " Display", status);
        return publicId;
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}
