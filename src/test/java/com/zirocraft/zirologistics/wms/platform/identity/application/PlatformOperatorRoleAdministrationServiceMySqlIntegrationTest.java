package com.zirocraft.zirologistics.wms.platform.identity.application;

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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Transactional
class PlatformOperatorRoleAdministrationServiceMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_platform_role_denial")
            .withUsername("platform_role_denial")
            .withPassword("platform_role_denial");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private PlatformOperatorRoleAdministrationService roleAdministration;
    @Autowired private JdbcTemplate jdbc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void missingPersistedPermissionDeniesRoleAssignmentAndRevocationWithoutMutationOrAudit() {
        String actor = operator("role-denial-actor");
        String target = operator("role-denial-target");
        String assignedRole = role("PLATFORM_ROLE_DENIAL_EXISTING");
        String unassignedRole = role("PLATFORM_ROLE_DENIAL_NEW");
        assignDirectly(target, assignedRole);
        authenticate(actor);

        long assignmentCountBefore = count("SELECT COUNT(*) FROM platform_operator_roles");
        long auditCountBefore = count("SELECT COUNT(*) FROM platform_audit_events");
        String assignOperation = uuid();
        String revokeOperation = uuid();

        assertThrows(PlatformOperatorRoleAdministrationRejectedException.class,
                () -> roleAdministration.assignRole(target, unassignedRole,
                        "Verified role assignment denial reason", assignOperation, null));
        assertThrows(PlatformOperatorRoleAdministrationRejectedException.class,
                () -> roleAdministration.revokeRole(target, assignedRole,
                        "Verified role revocation denial reason", revokeOperation));

        assertEquals(assignmentCountBefore, count("SELECT COUNT(*) FROM platform_operator_roles"));
        assertEquals(1L, count("""
                SELECT COUNT(*) FROM platform_operator_roles por
                JOIN platform_operators operator ON operator.id = por.operator_id
                JOIN platform_roles role ON role.id = por.role_id
                WHERE operator.public_id = ? AND role.role_code = ?
                  AND por.revoked_at IS NULL
                """, target, assignedRole));
        assertEquals(0L, count("SELECT COUNT(*) FROM platform_operator_roles por "
                + "JOIN platform_operators operator ON operator.id = por.operator_id "
                + "JOIN platform_roles role ON role.id = por.role_id "
                + "WHERE operator.public_id = ? AND role.role_code = ? AND por.revoked_at IS NULL",
                target, unassignedRole));
        assertEquals(auditCountBefore, count("SELECT COUNT(*) FROM platform_audit_events"));
        assertEquals(0L, count("SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref IN (?, ?)",
                assignOperation, revokeOperation));
    }

    private String operator(String prefix) {
        String publicId = uuid();
        jdbc.update("""
                INSERT INTO platform_operators
                  (public_id, email, password_hash, full_name, status, email_verified_at)
                VALUES (?, ?, 'not-a-real-hash', 'Role Denial Test Operator', 'ACTIVE', UTC_TIMESTAMP(6))
                """, publicId, prefix + "-" + uuid() + "@example.test");
        return publicId;
    }

    private String role(String code) {
        jdbc.update("""
                INSERT INTO platform_roles (public_id, role_code, role_name, description, is_system_role, status)
                VALUES (?, ?, 'Role Denial Test Role', 'Integration-only role', 0, 'ACTIVE')
                """, uuid(), code);
        return code;
    }

    private void assignDirectly(String operatorPublicId, String roleCode) {
        Long operatorId = jdbc.queryForObject(
                "SELECT id FROM platform_operators WHERE public_id = ?", Long.class, operatorPublicId);
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM platform_roles WHERE role_code = ?", Long.class, roleCode);
        jdbc.update("""
                INSERT INTO platform_operator_roles (operator_id, role_id, assigned_at)
                VALUES (?, ?, UTC_TIMESTAMP(6))
                """, operatorId, roleId);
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
