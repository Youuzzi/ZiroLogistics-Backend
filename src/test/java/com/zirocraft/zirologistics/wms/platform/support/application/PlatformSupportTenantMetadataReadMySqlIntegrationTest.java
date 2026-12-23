package com.zirocraft.zirologistics.wms.platform.support.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zirocraft.zirologistics.wms.platform.authorization.application.PlatformPermissionEvaluator;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.test.util.AopTestUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class PlatformSupportTenantMetadataReadMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_support_metadata_test")
            .withUsername("wms_support_metadata_test")
            .withPassword("wms_support_metadata_test");

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void grantLockAuditAndTenantMetadataReadShareOneTransactionAndFailClosed() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/wms-migration")
                .target(MigrationVersion.fromVersion("33"))
                .load()
                .migrate();

        DataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(DataSource.class, () -> dataSource);
            context.register(TestConfiguration.class);
            context.refresh();

            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            PlatformSupportGrantAccessEvaluator evaluator =
                    context.getBean(PlatformSupportGrantAccessEvaluator.class);
            PlatformSupportTenantMetadataReadService service =
                    context.getBean(PlatformSupportTenantMetadataReadService.class);

            String tenantPublicId = UUID.randomUUID().toString();
            String operatorPublicId = UUID.randomUUID().toString();
            String approverPublicId = UUID.randomUUID().toString();
            String grantPublicId = UUID.randomUUID().toString();
            String operationRef = UUID.randomUUID().toString();
            long tenantId = insertTenant(jdbc, tenantPublicId);
            long operatorId = insertOperator(jdbc, operatorPublicId, "requester@example.test");
            long approverId = insertOperator(jdbc, approverPublicId, "approver@example.test");
            assignPlatformOwner(jdbc, operatorId);
            long grantId = insertApprovedGrant(jdbc, grantPublicId, tenantId, operatorId,
                    approverId, operationRef);

            authenticate(operatorPublicId);
            assertThat(context.getBean(PlatformPermissionEvaluator.class)
                    .hasPermission(new PlatformAuthenticatedPrincipal(operatorPublicId, Instant.now()),
                            "PLATFORM_TENANT_METADATA_READ"))
                    .as("the seeded Platform Owner role must grant tenant metadata read")
                    .isTrue();
            Map<String, Object> persistedGrant = jdbc.queryForMap("""
                    SELECT support_grant.status, support_grant.revoked_at,
                           support_grant.starts_at <= UTC_TIMESTAMP(6) AS started,
                           support_grant.expires_at > UTC_TIMESTAMP(6) AS unexpired,
                           tenant.status AS tenant_status,
                           operator.status AS operator_status,
                           operator.email_verified_at IS NOT NULL AS email_verified,
                           grant_scope.scope_code
                      FROM platform_support_grants support_grant
                      JOIN tenants tenant ON tenant.id = support_grant.tenant_id
                      JOIN platform_operators operator
                        ON operator.id = support_grant.requested_by_operator_id
                      JOIN platform_support_grant_scopes grant_scope
                        ON grant_scope.grant_id = support_grant.id
                     WHERE support_grant.public_id = ?
                    """, grantPublicId);
            assertThat(persistedGrant)
                    .as("the approved support grant fixture must satisfy every persisted access condition")
                    .containsEntry("status", "APPROVED")
                    .containsEntry("revoked_at", null)
                    .containsEntry("started", 1L)
                    .containsEntry("unexpired", 1L)
                    .containsEntry("tenant_status", "ACTIVE")
                    .containsEntry("operator_status", "ACTIVE")
                    .containsEntry("email_verified", 1L)
                    .containsEntry("scope_code", "TENANT_METADATA_READ");
            var metadata = service.read(tenantPublicId, grantPublicId, operationRef);
            assertThat(metadata.tenantPublicId()).isEqualTo(tenantPublicId);
            assertThat(metadata.tenantCode()).isEqualTo("ACME-01");
            assertThat(metadata.displayName()).isEqualTo("Acme");
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref = ?",
                    operationRef)).isEqualTo(1);

            // Permission revocation must deny even while the support grant remains approved.
            jdbc.update("UPDATE platform_permissions SET status = 'INACTIVE' WHERE permission_code = 'PLATFORM_TENANT_METADATA_READ'");
            assertThatThrownBy(() -> service.read(tenantPublicId, grantPublicId,
                    UUID.randomUUID().toString()))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE subject_public_id = ?",
                    grantPublicId)).isEqualTo(1);
            jdbc.update("UPDATE platform_permissions SET status = 'ACTIVE' WHERE permission_code = 'PLATFORM_TENANT_METADATA_READ'");

            // The evaluator must never be callable outside the consumer's transaction.
            assertThatThrownBy(() -> evaluator.authorizeRead(tenantPublicId, grantPublicId,
                    PlatformSupportScope.TENANT_METADATA_READ, UUID.randomUUID().toString()))
                    .isInstanceOf(IllegalTransactionStateException.class);

            jdbc.update("""
                    UPDATE platform_support_grants
                       SET status = 'REVOKED', revoked_by_operator_id = ?,
                           revoked_at = UTC_TIMESTAMP(6)
                     WHERE id = ? AND status = 'APPROVED'
                    """, approverId, grantId);
            assertThatThrownBy(() -> service.read(tenantPublicId, grantPublicId,
                    UUID.randomUUID().toString()))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE subject_public_id = ?",
                    grantPublicId)).isEqualTo(1);

            // Expired and not-yet-started grants must deny access even when the scope and operator match.
            String expiredGrantPublicId = UUID.randomUUID().toString();
            insertApprovedGrant(jdbc, expiredGrantPublicId, tenantId, operatorId,
                    approverId, UUID.randomUUID().toString());
            jdbc.update("UPDATE platform_support_grants SET expires_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND) WHERE public_id = ?",
                    expiredGrantPublicId);
            assertThatThrownBy(() -> service.read(tenantPublicId, expiredGrantPublicId,
                    UUID.randomUUID().toString()))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE subject_public_id = ?",
                    expiredGrantPublicId)).isZero();

            String futureGrantPublicId = UUID.randomUUID().toString();
            insertApprovedGrant(jdbc, futureGrantPublicId, tenantId, operatorId,
                    approverId, UUID.randomUUID().toString());
            jdbc.update("""
                    UPDATE platform_support_grants
                       SET starts_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 1 HOUR),
                           expires_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 2 HOUR)
                     WHERE public_id = ?
                    """, futureGrantPublicId);
            assertThatThrownBy(() -> service.read(tenantPublicId, futureGrantPublicId,
                    UUID.randomUUID().toString()))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE subject_public_id = ?",
                    futureGrantPublicId)).isZero();

            // A valid grant cannot be replayed against a different tenant identifier.
            String validGrantForMismatchPublicId = UUID.randomUUID().toString();
            insertApprovedGrant(jdbc, validGrantForMismatchPublicId, tenantId, operatorId,
                    approverId, UUID.randomUUID().toString());
            String tenantMismatchOperation = UUID.randomUUID().toString();
            assertThatThrownBy(() -> service.read(UUID.randomUUID().toString(), validGrantForMismatchPublicId,
                    tenantMismatchOperation))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref = ?",
                    tenantMismatchOperation)).isZero();

            String secondGrantPublicId = UUID.randomUUID().toString();
            String duplicateOperationRef = UUID.randomUUID().toString();
            insertApprovedGrant(jdbc, secondGrantPublicId, tenantId, operatorId,
                    approverId, UUID.randomUUID().toString());
            insertExistingAudit(jdbc, operatorId, duplicateOperationRef);

            assertThatThrownBy(() -> service.read(tenantPublicId, secondGrantPublicId,
                    duplicateOperationRef))
                    .isInstanceOf(PlatformSupportGrantRejectedException.class);
            assertThat(count(jdbc, "SELECT COUNT(*) FROM platform_audit_events WHERE operation_ref = ?",
                    duplicateOperationRef)).isEqualTo(1);

            // A concurrent revoke must wait for an in-flight authorized read transaction.
            String concurrentGrantPublicId = UUID.randomUUID().toString();
            insertApprovedGrant(jdbc, concurrentGrantPublicId, tenantId, operatorId,
                    approverId, UUID.randomUUID().toString());
            long concurrentGrantId = jdbc.queryForObject(
                    "SELECT id FROM platform_support_grants WHERE public_id = ?",
                    Long.class, concurrentGrantPublicId);
            CountDownLatch readAuthorized = new CountDownLatch(1);
            CountDownLatch finishRead = new CountDownLatch(1);
            var executor = Executors.newFixedThreadPool(2);
            try {
                var inFlightRead = executor.submit(() -> {
                    authenticate(operatorPublicId);
                    return new TransactionTemplate(context.getBean(PlatformTransactionManager.class))
                            .execute(status -> {
                                evaluator.authorizeRead(tenantPublicId, concurrentGrantPublicId,
                                        PlatformSupportScope.TENANT_METADATA_READ, UUID.randomUUID().toString());
                                readAuthorized.countDown();
                                try {
                                    if (!finishRead.await(5, TimeUnit.SECONDS)) {
                                        throw new IllegalStateException("Timed out waiting to release support read");
                                    }
                                } catch (InterruptedException interrupted) {
                                    Thread.currentThread().interrupt();
                                    throw new IllegalStateException("Support read was interrupted", interrupted);
                                }
                                return null;
                            });
                });

                assertThat(readAuthorized.await(5, TimeUnit.SECONDS)).isTrue();
                var revoke = executor.submit(() -> jdbc.update("""
                        UPDATE platform_support_grants
                           SET status = 'REVOKED', revoked_by_operator_id = ?,
                               revoked_at = UTC_TIMESTAMP(6)
                         WHERE id = ? AND status = 'APPROVED'
                        """, approverId, concurrentGrantId));

                assertThatThrownBy(() -> revoke.get(300, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                finishRead.countDown();
                inFlightRead.get(5, TimeUnit.SECONDS);
                assertThat(revoke.get(5, TimeUnit.SECONDS)).isEqualTo(1);

                assertThatThrownBy(() -> service.read(tenantPublicId, concurrentGrantPublicId,
                        UUID.randomUUID().toString()))
                        .isInstanceOf(PlatformSupportGrantRejectedException.class);
            } finally {
                finishRead.countDown();
                executor.shutdownNow();
                assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    private static void authenticate(String operatorPublicId) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        new PlatformAuthenticatedPrincipal(operatorPublicId, Instant.now()), null, List.of()));
    }

    private static void assignPlatformOwner(JdbcTemplate jdbc, long operatorId) {
        jdbc.update("""
                INSERT INTO platform_operator_roles (operator_id, role_id, assigned_at)
                SELECT ?, id, UTC_TIMESTAMP(6) FROM platform_roles WHERE role_code = 'PLATFORM_OWNER'
                """, operatorId);
    }

    private static long insertTenant(JdbcTemplate jdbc, String publicId) {
        jdbc.update("""
                INSERT INTO tenants
                  (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, 'ACME-01', 'Acme Logistics PT', 'Acme', 'ACTIVE', 'Asia/Jakarta', 'IDR')
                """, publicId);
        return jdbc.queryForObject("SELECT id FROM tenants WHERE public_id = ?", Long.class, publicId);
    }

    private static long insertOperator(JdbcTemplate jdbc, String publicId, String email) {
        jdbc.update("""
                INSERT INTO platform_operators
                  (public_id, email, password_hash, full_name, status, email_verified_at)
                VALUES (?, ?, '$argon2id$integration-test', 'Platform Operator', 'ACTIVE', UTC_TIMESTAMP(6))
                """, publicId, email);
        return jdbc.queryForObject("SELECT id FROM platform_operators WHERE public_id = ?", Long.class, publicId);
    }

    private static long insertApprovedGrant(JdbcTemplate jdbc, String publicId, long tenantId,
                                            long requesterId, long approverId, String requestOperation) {
        jdbc.update("""
                INSERT INTO platform_support_grants
                  (public_id, tenant_id, requested_by_operator_id, approved_by_operator_id,
                   operation_ref, purpose, status, starts_at, expires_at, approved_at)
                VALUES (?, ?, ?, ?, ?, 'Approved tenant metadata support inspection',
                        'APPROVED', DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 60 SECOND),
                        DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 1 HOUR), UTC_TIMESTAMP(6))
                """, publicId, tenantId, requesterId, approverId, requestOperation);
        long grantId = jdbc.queryForObject(
                "SELECT id FROM platform_support_grants WHERE public_id = ?", Long.class, publicId);
        jdbc.update("""
                INSERT INTO platform_support_grant_scopes (grant_id, scope_code)
                VALUES (?, 'TENANT_METADATA_READ')
                """, grantId);
        return grantId;
    }

    private static void insertExistingAudit(JdbcTemplate jdbc, long actorId, String operationRef) {
        jdbc.update("""
                INSERT INTO platform_audit_events
                  (public_id, actor_operator_id, operation_ref, event_type,
                   subject_type, subject_public_id, reason, change_payload)
                VALUES (?, ?, ?, 'TEST_EXISTING_AUDIT', 'SUPPORT_GRANT', ?,
                        'Pre-existing operation reference', '{}')
                """, UUID.randomUUID().toString(), actorId, operationRef, UUID.randomUUID().toString());
    }

    private static int count(JdbcTemplate jdbc, String sql, String value) {
        return jdbc.queryForObject(sql, Integer.class, value);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TestConfiguration {
        @Bean JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean PlatformPermissionEvaluator platformPermissionEvaluator(JdbcTemplate jdbc) {
            return new PlatformPermissionEvaluator(jdbc);
        }

        @Bean PlatformSupportGrantAccessEvaluator accessEvaluator(
                JdbcTemplate jdbc, ObjectMapper objectMapper, PlatformPermissionEvaluator permissions) {
            return new PlatformSupportGrantAccessEvaluator(jdbc, objectMapper, permissions);
        }

        @Bean PlatformSupportTenantMetadataReadService metadataReadService(
                PlatformSupportGrantAccessEvaluator evaluator, JdbcTemplate jdbc) {
            return new PlatformSupportTenantMetadataReadService(evaluator, jdbc);
        }
    }
}
