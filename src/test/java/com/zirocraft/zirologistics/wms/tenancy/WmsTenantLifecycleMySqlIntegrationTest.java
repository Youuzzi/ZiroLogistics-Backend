package com.zirocraft.zirologistics.wms.tenancy;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.tenancy.application.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
class WmsTenantLifecycleMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_tenant_lifecycle_test")
            .withUsername("wms_tenant_lifecycle_test")
            .withPassword("wms_tenant_lifecycle_test");

    @DynamicPropertySource
    static void configureWmsDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private WmsTenantLifecycleService lifecycleService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void suspendsReactivatesAndClosesOnlyThroughAuditedStateTransitions() {
        String tenantPublicId = createTenant("LIFECYCLE_" + UUID.randomUUID().toString().substring(0, 8));
        String suspendRef = UUID.randomUUID().toString();

        WmsTenantLifecycleResult suspended = lifecycleService.transition(
                WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                "Operator suspension after verified billing review", suspendRef, "operator-console:production", null);
        assertEquals("ACTIVE", suspended.previousStatus());
        assertEquals("SUSPENDED", suspended.currentStatus());
        assertFalse(suspended.alreadyApplied());
        assertEquals("SUSPENDED", tenantStatus(tenantPublicId));
        assertEquals(1L, tenantVersion(tenantPublicId));

        WmsTenantLifecycleResult repeated = lifecycleService.transition(
                WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                "Operator suspension after verified billing review", suspendRef, "operator-console:production", null);
        assertTrue(repeated.alreadyApplied());
        assertEquals(1L, tenantVersion(tenantPublicId));

        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                        "A different reason for the same operation", suspendRef, "operator-console:production", null));
        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                        "Operator suspension after verified billing review", suspendRef, "different-operator", null));
        assertEquals(1L, tenantVersion(tenantPublicId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE subject_public_id = ? AND operation_ref = ?
                """, Integer.class, tenantPublicId, suspendRef));

        WmsTenantLifecycleResult reactivated = lifecycleService.transition(
                WmsTenantLifecycleAction.REACTIVATE, tenantPublicId,
                "Operator reactivation after issue resolution", UUID.randomUUID().toString(), "operator-console:production", null);
        assertEquals("ACTIVE", reactivated.currentStatus());
        assertEquals(2L, tenantVersion(tenantPublicId));

        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.CLOSE, tenantPublicId,
                        "Operator closure after tenant requested closure", UUID.randomUUID().toString(),
                        "operator-console:production", "CLOSE:wrong-code"));
        assertEquals("ACTIVE", tenantStatus(tenantPublicId));

        lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                "Operator suspension before approved tenant closure", UUID.randomUUID().toString(), "operator-console:production", null);
        WmsTenantLifecycleResult closed = lifecycleService.transition(
                WmsTenantLifecycleAction.CLOSE, tenantPublicId,
                "Operator closure after tenant requested closure", UUID.randomUUID().toString(),
                "operator-console:production", "CLOSE:" + tenantCode(tenantPublicId));
        assertEquals("SUSPENDED", closed.previousStatus());
        assertEquals("CLOSED", closed.currentStatus());
        assertEquals("CLOSED", tenantStatus(tenantPublicId));
        assertEquals(4L, tenantVersion(tenantPublicId));

        assertEquals(4, jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE subject_public_id = ? AND actor_type = 'PLATFORM_OPERATOR'
                """, Integer.class, tenantPublicId));
        assertEquals(4, jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE subject_public_id = ? AND operation_ref IS NOT NULL
                """, Integer.class, tenantPublicId));
        assertEquals(4, jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE subject_public_id = ? AND actor_reference = 'operator-console:production'
                """, Integer.class, tenantPublicId));
        assertTrue(jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE subject_public_id = ? AND actor_membership_id IS NULL
                  AND event_type = 'TENANT_CLOSED'
                """, Integer.class, tenantPublicId) == 1);
        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.REACTIVATE, tenantPublicId,
                        "Attempt to reopen a closed tenant is forbidden", UUID.randomUUID().toString(), "operator-console:production", null));
    }

    @Test
    void concurrentIdenticalOperationReferenceAppliesExactlyOnce() throws Exception {
        String tenantPublicId = createTenant("LIFECYCLE_" + UUID.randomUUID().toString().substring(0, 8));
        String operationRef = UUID.randomUUID().toString();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<WmsTenantLifecycleResult> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent lifecycle test did not start");
                }
                return lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                        "Concurrent suspension after verified operational review", operationRef,
                        "operator-console:concurrency-test", null);
            });
            Future<WmsTenantLifecycleResult> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent lifecycle test did not start");
                }
                return lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                        "Concurrent suspension after verified operational review", operationRef,
                        "operator-console:concurrency-test", null);
            });

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            WmsTenantLifecycleResult firstResult = first.get(30, TimeUnit.SECONDS);
            WmsTenantLifecycleResult secondResult = second.get(30, TimeUnit.SECONDS);

            assertNotEquals(firstResult.alreadyApplied(), secondResult.alreadyApplied());
            assertEquals("SUSPENDED", tenantStatus(tenantPublicId));
            assertEquals(1L, tenantVersion(tenantPublicId));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM tenant_audit_events
                    WHERE subject_public_id = ? AND operation_ref = ?
                    """, Integer.class, tenantPublicId, operationRef));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsDirectActiveToClosedTransitionAndInvalidOperationReference() {
        String tenantPublicId = createTenant("LIFECYCLE_" + UUID.randomUUID().toString().substring(0, 8));
        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.CLOSE, tenantPublicId,
                        "Direct closure from active state is forbidden", UUID.randomUUID().toString(),
                        "operator-console:production", "CLOSE:" + tenantCode(tenantPublicId)));
        assertThrows(WmsTenantLifecycleRejectedException.class, () ->
                lifecycleService.transition(WmsTenantLifecycleAction.SUSPEND, tenantPublicId,
                        "Valid operator reason for state change", "not-a-uuid", "operator-console:production", null));
        assertEquals("ACTIVE", tenantStatus(tenantPublicId));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_audit_events WHERE subject_public_id = ?
                """, Integer.class, tenantPublicId));
    }

    private String createTenant(String code) {
        String publicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO tenants (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, ?, 'Lifecycle Test Legal', 'Lifecycle Test', 'ACTIVE', 'Asia/Jakarta', 'IDR')
                """, publicId, code);
        return publicId;
    }

    private String tenantStatus(String publicId) {
        return jdbc.queryForObject("SELECT status FROM tenants WHERE public_id = ?", String.class, publicId);
    }

    private String tenantCode(String publicId) {
        return jdbc.queryForObject("SELECT tenant_code FROM tenants WHERE public_id = ?", String.class, publicId);
    }

    private long tenantVersion(String publicId) {
        return jdbc.queryForObject("SELECT version FROM tenants WHERE public_id = ?", Long.class, publicId);
    }
}
