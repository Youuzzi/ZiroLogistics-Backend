package com.zirocraft.zirologistics.wms.reporting.application;

import com.zirocraft.zirologistics.wms.authorization.application.WmsMembershipAccess;
import com.zirocraft.zirologistics.wms.authorization.application.WmsMembershipAccessService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WmsOperationalReportingTenantQueryScopeTest {
    private static final long TENANT_ID = 73L;

    @Test
    void everyWorkflowStatusQueryUsesTheResolvedTenantId() {
        WmsMembershipAccessService accessService = mock(WmsMembershipAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        WmsOperationalReportingService service = new WmsOperationalReportingService(accessService, jdbc);
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public", TENANT_ID, "tenant-public", 91L, "membership-public", Set.of());
        when(accessService.resolve("user-public", "membership-public")).thenReturn(
                new WmsMembershipAccess(11L, "user-public", TENANT_ID, "tenant-public",
                        91L, "membership-public", Set.of("WMS_OPERATIONAL_REPORT_READ")));
        when(jdbc.queryForObject(anyString(), eq(LocalDateTime.class))).thenReturn(LocalDateTime.now());
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of());
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        Map<String, Object> summary = service.operationalSummary(principal);

        @SuppressWarnings("unchecked")
        Map<String, Object> workflows = (Map<String, Object>) summary.get("workflowDocumentsByStatus");
        assertEquals(Set.of("inboundReceipts", "putawayTasks", "outboundShipments",
                "interWarehouseTransfers", "replenishmentTasks", "stockCounts", "inventoryAdjustments"),
                workflows.keySet());

        verify(jdbc).queryForMap(org.mockito.ArgumentMatchers.contains("WHERE tenant_id = ?"), eq(TENANT_ID));
        for (String table : List.of("inbound_receipts", "putaway_tasks", "outbound_shipments",
                "stock_transfers", "replenishment_tasks", "stock_counts", "inventory_adjustments")) {
            verify(jdbc).queryForList(
                    org.mockito.ArgumentMatchers.contains("FROM " + table + " WHERE tenant_id = ?"),
                    eq(TENANT_ID));
        }
        assertTrue(workflows.values().stream().allMatch(value -> value instanceof List<?>));
    }
}
