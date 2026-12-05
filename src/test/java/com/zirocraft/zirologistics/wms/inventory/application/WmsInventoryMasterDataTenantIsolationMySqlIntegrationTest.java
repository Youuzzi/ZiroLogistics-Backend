package com.zirocraft.zirologistics.wms.inventory.application;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.junit.jupiter.api.Tag;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Tag("adversarial")
class WmsInventoryMasterDataTenantIsolationMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_item_master_tenant_test")
            .withUsername("wms_item_master_test")
            .withPassword("wms_item_master_test");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private WmsInventoryMasterDataService service;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void foreignTenantParentsAndNestedIdentifiersAreRejectedWithoutCrossTenantMutation() {
        Fixture tenantA = fixture("IMA");
        Fixture tenantB = fixture("IMB");

        String categoryB = category(tenantB, "FOREIGN");
        String categoryA = category(tenantA, "OWN");
        String itemA = item(tenantA, "ITEM-A", null);
        String itemB = item(tenantB, "ITEM-B", categoryB);
        String identifierB = (String) service.addIdentifier(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.IdentifierCommand(
                        "BARCODE", "BAR-" + UUID.randomUUID(), true)).get("public_id");
        String lotB = (String) service.createLot(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.LotCommand(
                        "LOT-" + UUID.randomUUID(), null, null, null, null, null)).get("public_id");
        service.addUomConversion(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.UomConversionCommand(
                        "EA", "CASE", new BigDecimal("12.00000000")));

        long categoriesABefore = count("SELECT COUNT(*) FROM item_categories WHERE tenant_id = ?", tenantA.tenantId());
        long itemsABefore = count("SELECT COUNT(*) FROM items WHERE tenant_id = ?", tenantA.tenantId());

        assertThrows(WmsResourceNotFoundException.class, () -> service.createCategory(
                tenantA.principal(),
                new WmsInventoryMasterDataService.CategoryCommand(
                        "CHILD-A", "Child A", null, categoryB)));
        assertThrows(WmsResourceNotFoundException.class, () -> service.updateCategory(
                tenantA.principal(), categoryA,
                new WmsInventoryMasterDataService.CategoryCommand(
                        "OWN-UPDATED", "Updated Own Category", null, categoryB), 0));
        assertThrows(WmsResourceNotFoundException.class, () -> service.updateItem(
                tenantA.principal(), itemA,
                new WmsInventoryMasterDataService.ItemCommand(
                        "ITEM-A-UPDATED-" + UUID.randomUUID().toString().substring(0, 8),
                        "Updated Item A", null, categoryB, "EA", "LOT", true, true, true, BigDecimal.ZERO), 0));
        assertThrows(WmsResourceNotFoundException.class, () -> item(tenantA, "ITEM-FOREIGN-CATEGORY", categoryB));
        assertThrows(WmsResourceNotFoundException.class, () -> service.getItem(tenantA.principal(), itemB));
        assertThrows(WmsResourceNotFoundException.class, () -> service.listIdentifiers(tenantA.principal(), itemB));
        assertThrows(WmsResourceNotFoundException.class, () -> service.createLot(
                tenantA.principal(), itemB,
                new WmsInventoryMasterDataService.LotCommand(
                        "FOREIGN-LOT-" + UUID.randomUUID(), null, null, null, null, null)));
        assertThrows(WmsResourceNotFoundException.class, () -> service.addUomConversion(
                tenantA.principal(), itemB,
                new WmsInventoryMasterDataService.UomConversionCommand(
                        "EA", "CASE", new BigDecimal("12.00000000"))));
        assertThrows(WmsResourceNotFoundException.class, () -> service.changeLotStatus(
                tenantA.principal(), itemA, lotB, "BLOCKED", 0));
        assertThrows(WmsResourceNotFoundException.class, () -> service.updateIdentifier(
                tenantA.principal(), itemA, identifierB,
                new WmsInventoryMasterDataService.IdentifierCommand(
                        "BARCODE", "CROSS-" + UUID.randomUUID(), true)));
        assertThrows(WmsResourceNotFoundException.class,
                () -> service.removeIdentifier(tenantA.principal(), itemA, identifierB));
        assertThrows(WmsResourceNotFoundException.class, () -> service.deactivateUomConversion(
                tenantA.principal(), itemA, "EA", "CASE"));

        assertEquals(categoriesABefore,
                count("SELECT COUNT(*) FROM item_categories WHERE tenant_id = ?", tenantA.tenantId()));
        assertEquals(itemsABefore,
                count("SELECT COUNT(*) FROM items WHERE tenant_id = ?", tenantA.tenantId()));
        assertEquals(1, count("SELECT COUNT(*) FROM item_categories WHERE tenant_id = ? AND public_id = ?",
                tenantB.tenantId(), categoryB));
        assertEquals(1, count("SELECT COUNT(*) FROM items WHERE tenant_id = ? AND public_id = ?",
                tenantB.tenantId(), itemB));
        assertEquals(1, count("SELECT COUNT(*) FROM item_identifiers WHERE tenant_id = ? AND public_id = ?",
                tenantB.tenantId(), identifierB));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_lots WHERE tenant_id = ? AND public_id = ?",
                tenantB.tenantId(), lotB));
        assertEquals(1, count("SELECT COUNT(*) FROM item_uom_conversions WHERE tenant_id = ? AND item_id = "
                + "(SELECT id FROM items WHERE tenant_id = ? AND public_id = ?)",
                tenantB.tenantId(), tenantB.tenantId(), itemB));
    }

    @Test
    void pagedItemContentAndCountRemainScopedToTheAuthenticatedTenant() {
        Fixture tenantA = fixture("PAGEA");
        Fixture tenantB = fixture("PAGEB");

        String itemA1 = item(tenantA, "A-ITEM-1", null);
        String itemA2 = item(tenantA, "A-ITEM-2", null);
        item(tenantB, "B-ITEM-1", null);
        item(tenantB, "B-ITEM-2", null);
        item(tenantB, "B-ITEM-3", null);

        @SuppressWarnings("unchecked")
        Map<String, Object> tenantAFirstPage = service.listItemsPage(tenantA.principal(), 0, 1);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tenantAContent =
                (List<Map<String, Object>>) tenantAFirstPage.get("content");

        assertEquals(2L, ((Number) tenantAFirstPage.get("totalElements")).longValue());
        assertEquals(1, tenantAContent.size());
        assertEquals(2L, ((Number) tenantAFirstPage.get("totalPages")).longValue());
        assertTrue(Set.of(itemA1, itemA2).contains(tenantAContent.getFirst().get("public_id")));

        @SuppressWarnings("unchecked")
        Map<String, Object> tenantBFirstPage = service.listItemsPage(tenantB.principal(), 0, 2);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tenantBContent =
                (List<Map<String, Object>>) tenantBFirstPage.get("content");

        assertEquals(3L, ((Number) tenantBFirstPage.get("totalElements")).longValue());
        assertEquals(2, tenantBContent.size());
        assertTrue(tenantBContent.stream()
                .allMatch(row -> ((String) row.get("sku")).startsWith("B-ITEM-")));
    }


    @Test
    void foreignTenantItemIdentifierLookupAndNestedCollectionsAreNotDisclosed() {
        Fixture tenantA = fixture("LOOKA");
        Fixture tenantB = fixture("LOOKB");

        String itemB = item(tenantB, "FOREIGN-LOOKUP", null);
        String barcodeB = "FOREIGN-BAR-" + UUID.randomUUID();
        String identifierB = (String) service.addIdentifier(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.IdentifierCommand("BARCODE", barcodeB, true))
                .get("public_id");
        String lotB = (String) service.createLot(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.LotCommand(
                        "FOREIGN-LOT-" + UUID.randomUUID(), null, null, null, null, null))
                .get("public_id");
        service.addUomConversion(tenantB.principal(), itemB,
                new WmsInventoryMasterDataService.UomConversionCommand(
                        "EA", "CASE", new BigDecimal("12.00000000")));

        assertThrows(WmsResourceNotFoundException.class, () -> service.lookupItemByIdentifier(
                tenantA.principal(), "BARCODE", barcodeB));
        assertThrows(WmsResourceNotFoundException.class,
                () -> service.listLots(tenantA.principal(), itemB, null));
        assertThrows(WmsResourceNotFoundException.class,
                () -> service.listUomConversions(tenantA.principal(), itemB));

        assertEquals(1, count("""
                SELECT COUNT(*) FROM items WHERE tenant_id = ? AND public_id = ?
                """, tenantB.tenantId(), itemB));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM item_identifiers WHERE tenant_id = ? AND public_id = ?
                """, tenantB.tenantId(), identifierB));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM inventory_lots WHERE tenant_id = ? AND public_id = ?
                """, tenantB.tenantId(), lotB));
    }

    private String category(Fixture fixture, String code) {
        return (String) service.createCategory(fixture.principal(),
                new WmsInventoryMasterDataService.CategoryCommand(
                        code + "-" + UUID.randomUUID().toString().substring(0, 8),
                        "Category " + code, null, null)).get("public_id");
    }

    private String item(Fixture fixture, String sku, String categoryPublicId) {
        return (String) service.createItem(fixture.principal(),
                new WmsInventoryMasterDataService.ItemCommand(
                        sku + "-" + UUID.randomUUID().toString().substring(0, 8),
                        "Item " + sku, null, categoryPublicId, "EA", "LOT",
                        true, true, true, BigDecimal.ZERO)).get("public_id");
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
                VALUES (?, ?, ?, ?, 'Inventory master-data isolation test role', 0, 'ACTIVE')
                """, rolePublicId, tenantId, prefix + "_ITEM_ROLE", prefix + " Item Role");
        long roleId = jdbc.queryForObject(
                "SELECT id FROM roles WHERE tenant_id=? AND public_id=?", Long.class, tenantId, rolePublicId);
        jdbc.update("INSERT INTO membership_roles (tenant_id, membership_id, role_id) VALUES (?, ?, ?)",
                tenantId, membershipId, roleId);
        jdbc.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT ?, id FROM permissions
                WHERE permission_code IN (
                    'WMS_ITEM_READ', 'WMS_ITEM_CREATE', 'WMS_ITEM_UPDATE',
                    'WMS_ITEM_CATEGORY_READ', 'WMS_ITEM_CATEGORY_MANAGE',
                    'WMS_ITEM_IDENTIFIER_MANAGE', 'WMS_ITEM_UOM_CONVERSION_MANAGE',
                    'WMS_LOT_READ', 'WMS_LOT_MANAGE', 'WMS_UOM_CATALOG_READ'
                )
                """, roleId);

        return new Fixture(tenantId, new WmsAuthenticatedPrincipal(
                userPublicId, tenantId, tenantPublicId, membershipId, membershipPublicId, Set.of()));
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    private record Fixture(long tenantId, WmsAuthenticatedPrincipal principal) {}
}
