package com.zirocraft.zirologistics.wms.reporting.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.inventory.application.WmsInventoryPostingService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Tag("adversarial")
class WmsOperationalReportingMySqlTenantIsolationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("wms_reporting_iso")
            .withUsername("wms_reporting_iso")
            .withPassword("wms_reporting_iso");

    @DynamicPropertySource
    static void configureWmsDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private WmsOperationalReportingService reportingService;
    @Autowired private WmsInventoryPostingService postingService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void operationalInventorySummaryIncludesOnlyTheAuthenticatedTenantsInventory() throws Exception {
        Fixture tenantA = fixture("REPORT_A");
        Fixture tenantB = fixture("REPORT_B");

        receive(tenantA, "5.0000");
        receive(tenantB, "20.0000");
        seedWorkflowDocuments(tenantA, tenantB);

        Map<String, Object> summary = reportingService.operationalSummary(tenantA.principal());
        assertEquals(Instant.class, summary.get("generatedAtUtc").getClass());
        JsonNode serialized = objectMapper.readTree(objectMapper.writeValueAsString(summary));
        assertEquals(true, serialized.get("generatedAtUtc").asText().endsWith("Z"));
        @SuppressWarnings("unchecked")
        Map<String, Object> inventory = (Map<String, Object>) summary.get("inventoryPosition");

        assertEquals(new BigDecimal("5.0000"), inventory.get("onHandQty"));
        assertEquals(1L, ((Number) inventory.get("distinctItemCount")).longValue());
        assertEquals(1L, ((Number) inventory.get("warehousesWithInventoryCount")).longValue());
        assertWorkflowStatuses(summary, "DRAFT");

        Map<String, Object> tenantBSummary = reportingService.operationalSummary(tenantB.principal());
        assertWorkflowStatuses(tenantBSummary, "CANCELLED");
    }

    @SuppressWarnings("unchecked")
    private void assertWorkflowStatuses(Map<String, Object> summary, String expectedStatus) {
        Map<String, Object> workflows = (Map<String, Object>) summary.get("workflowDocumentsByStatus");
        assertEquals(Set.of("inboundReceipts", "putawayTasks", "outboundShipments",
                "interWarehouseTransfers", "replenishmentTasks", "stockCounts", "inventoryAdjustments"),
                workflows.keySet());
        for (Object value : workflows.values()) {
            List<Map<String, Object>> rows = (List<Map<String, Object>>) value;
            assertEquals(1, rows.size());
            assertEquals(expectedStatus, rows.get(0).get("status"));
            assertEquals(1L, ((Number) rows.get(0).get("documentCount")).longValue());
        }
    }

    private void seedWorkflowDocuments(Fixture tenantA, Fixture tenantB) {
        insertWorkflowDocuments(tenantA, "DRAFT");
        insertWorkflowDocuments(tenantB, "CANCELLED");
    }

    private void insertWorkflowDocuments(Fixture f, String status) {
        String receiptPublicId = uuid();
        jdbc.update("""
                INSERT INTO inbound_receipts
                  (public_id, tenant_id, warehouse_id, supplier_partner_id, document_number,
                   receiving_location_id, created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, receiptPublicId, f.tenantId(), f.warehouseId(), f.partnerId(),
                "RPT-" + uuid(), f.locationId(), f.membershipId(), status);
        long receiptId = jdbc.queryForObject(
                "SELECT id FROM inbound_receipts WHERE tenant_id=? AND public_id=?",
                Long.class, f.tenantId(), receiptPublicId);

        jdbc.update("""
                INSERT INTO putaway_tasks
                  (public_id, tenant_id, warehouse_id, inbound_receipt_id, task_number,
                   created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), receiptId,
                "PUT-" + uuid(), f.membershipId(), status);
        jdbc.update("""
                INSERT INTO outbound_shipments
                  (public_id, tenant_id, warehouse_id, customer_partner_id, document_number,
                   created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), f.partnerId(),
                "OUT-" + uuid(), f.membershipId(), status);
        jdbc.update("""
                INSERT INTO stock_transfers
                  (public_id, tenant_id, source_warehouse_id, destination_warehouse_id,
                   document_number, created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), f.secondWarehouseId(),
                "TRF-" + uuid(), f.membershipId(), status);
        jdbc.update("""
                INSERT INTO replenishment_tasks
                  (public_id, tenant_id, warehouse_id, task_number, created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), "REP-" + uuid(), f.membershipId(), status);
        jdbc.update("""
                INSERT INTO stock_counts
                  (public_id, tenant_id, warehouse_id, document_number, created_by_membership_id, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), "CNT-" + uuid(), f.membershipId(), status);
        jdbc.update("""
                INSERT INTO inventory_adjustments
                  (public_id, tenant_id, warehouse_id, document_number, reason_code,
                   created_by_membership_id, status)
                VALUES (?, ?, ?, ?, 'REPORTING_TEST', ?, ?)
                """, uuid(), f.tenantId(), f.warehouseId(), "ADJ-" + uuid(), f.membershipId(), status);
    }

    private void receive(Fixture f, String quantity) {
        postingService.post(f.principal(), new WmsInventoryPostingService.PostingCommand(
                UUID.randomUUID(), "RECEIPT",
                List.of(new WmsInventoryPostingService.PostingLeg(
                        f.warehousePublicId(), f.locationPublicId(), f.itemPublicId(),
                        null, null, null, "AVAILABLE", new BigDecimal(quantity))),
                "Reporting tenant isolation integration receipt"));
    }

    private Fixture fixture(String prefix) {
        String tenantPublicId = uuid();
        jdbc.update("""
                INSERT INTO tenants (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, ?, ?, ?, 'ACTIVE', 'Asia/Jakarta', 'IDR')
                """, tenantPublicId, prefix + "_" + uuid().replace("-", "").substring(0, 10),
                prefix + " Legal", prefix + " Tenant");
        long tenantId = jdbc.queryForObject("SELECT id FROM tenants WHERE public_id=?", Long.class, tenantPublicId);

        String userPublicId = uuid();
        jdbc.update("""
                INSERT INTO users (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, 'test-hash-not-used', ?, 'ACTIVE')
                """, userPublicId, prefix.toLowerCase() + "-" + uuid() + "@example.test", prefix + " User");
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id=?", Long.class, userPublicId);

        String membershipPublicId = uuid();
        jdbc.update("""
                INSERT INTO tenant_memberships (public_id, tenant_id, user_id, status, joined_at)
                VALUES (?, ?, ?, 'ACTIVE', UTC_TIMESTAMP(6))
                """, membershipPublicId, tenantId, userId);
        long membershipId = jdbc.queryForObject(
                "SELECT id FROM tenant_memberships WHERE tenant_id=? AND public_id=?",
                Long.class, tenantId, membershipPublicId);

        String rolePublicId = uuid();
        jdbc.update("""
                INSERT INTO roles (public_id, tenant_id, role_code, role_name, description, is_system_role, status)
                VALUES (?, ?, ?, ?, 'Reporting integration role', 0, 'ACTIVE')
                """, rolePublicId, tenantId, prefix + "_ROLE", prefix + " Role");
        long roleId = jdbc.queryForObject(
                "SELECT id FROM roles WHERE tenant_id=? AND public_id=?", Long.class, tenantId, rolePublicId);
        jdbc.update("INSERT INTO membership_roles (tenant_id, membership_id, role_id) VALUES (?, ?, ?)",
                tenantId, membershipId, roleId);
        jdbc.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT ?, id FROM permissions
                WHERE permission_code IN ('WMS_INVENTORY_POST', 'WMS_OPERATIONAL_REPORT_READ')
                """, roleId);

        String warehousePublicId = uuid();
        jdbc.update("""
                INSERT INTO warehouses (public_id, tenant_id, warehouse_code, warehouse_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, warehousePublicId, tenantId, prefix + "_WH", prefix + " Warehouse");
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, tenantId, warehousePublicId);

        String secondWarehousePublicId = uuid();
        jdbc.update("""
                INSERT INTO warehouses (public_id, tenant_id, warehouse_code, warehouse_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, secondWarehousePublicId, tenantId, prefix + "_WH2", prefix + " Second Warehouse");
        long secondWarehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, tenantId, secondWarehousePublicId);

        String partnerPublicId = uuid();
        jdbc.update("""
                INSERT INTO business_partners (public_id, tenant_id, partner_code, partner_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, partnerPublicId, tenantId, prefix + "_PARTNER", prefix + " Partner");
        long partnerId = jdbc.queryForObject(
                "SELECT id FROM business_partners WHERE tenant_id=? AND public_id=?",
                Long.class, tenantId, partnerPublicId);

        String locationPublicId = uuid();
        jdbc.update("""
                INSERT INTO warehouse_locations
                  (public_id, tenant_id, warehouse_id, location_code, location_name, location_type, status)
                VALUES (?, ?, ?, ?, ?, 'STORAGE', 'ACTIVE')
                """, locationPublicId, tenantId, warehouseId, prefix + "_LOC", prefix + " Location");
        long locationId = jdbc.queryForObject(
                "SELECT id FROM warehouse_locations WHERE tenant_id=? AND public_id=?",
                Long.class, tenantId, locationPublicId);

        String itemPublicId = uuid();
        jdbc.update("""
                INSERT INTO items (public_id, tenant_id, sku, item_name, base_uom_id, tracking_method, status)
                VALUES (?, ?, ?, ?, (SELECT id FROM units_of_measure WHERE uom_code='EA'), 'NONE', 'ACTIVE')
                """, itemPublicId, tenantId, prefix + "_SKU", prefix + " Item");

        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                userPublicId, tenantId, tenantPublicId, membershipId, membershipPublicId, Set.of());
        return new Fixture(tenantId, warehouseId, secondWarehouseId, membershipId, partnerId, locationId,
                warehousePublicId, locationPublicId, itemPublicId, principal);
    }

    private String uuid() {
        return UUID.randomUUID().toString();
    }

    private record Fixture(long tenantId, long warehouseId, long secondWarehouseId,
                           long membershipId, long partnerId, long locationId, String warehousePublicId,
                           String locationPublicId, String itemPublicId,
                           WmsAuthenticatedPrincipal principal) {}
}
