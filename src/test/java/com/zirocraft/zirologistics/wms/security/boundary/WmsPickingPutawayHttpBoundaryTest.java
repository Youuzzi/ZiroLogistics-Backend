package com.zirocraft.zirologistics.wms.security.boundary;

import com.zirocraft.zirologistics.wms.picking.application.WmsPickingManagementService;
import com.zirocraft.zirologistics.wms.picking.http.WmsPickingManagementController;
import com.zirocraft.zirologistics.wms.putaway.application.WmsPutawayManagementService;
import com.zirocraft.zirologistics.wms.putaway.http.WmsPutawayManagementController;
import com.zirocraft.zirologistics.wms.adjustment.application.WmsInventoryAdjustmentService;
import com.zirocraft.zirologistics.wms.adjustment.http.WmsInventoryAdjustmentController;
import com.zirocraft.zirologistics.wms.shipping.application.WmsShippingManagementService;
import com.zirocraft.zirologistics.wms.shipping.http.WmsShippingManagementController;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationToken;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {WmsPickingManagementController.class, WmsPutawayManagementController.class, WmsInventoryAdjustmentController.class, WmsShippingManagementController.class})
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsPickingManagementController.class,
        WmsPutawayManagementController.class, WmsInventoryAdjustmentController.class,
        WmsShippingManagementController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {
        "wms.security.jwt.enabled=true",
        "wms.security.http.auth-endpoints-enabled=false"
})
class WmsPickingPutawayHttpBoundaryTest {
    private static final String PICKING_ROUTE = "/api/wms/v1/tenants/current/picking-tasks";
    private static final String PUTAWAY_ROUTE = "/api/wms/v1/tenants/current/putaway-tasks";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(name = "wmsAccessJwtDecoder")
    private JwtDecoder accessJwtDecoder;
    @MockitoBean(name = "wmsTenantSelectionJwtDecoder")
    private JwtDecoder tenantSelectionDecoder;
    @MockitoBean
    private WmsJwtAuthenticationConverter authenticationConverter;
    @MockitoBean
    private WmsPickingManagementService pickingService;
    @MockitoBean
    private WmsPutawayManagementService putawayService;
    @MockitoBean
    private WmsInventoryAdjustmentService adjustmentService;
    @MockitoBean
    private WmsShippingManagementService shippingService;

    @Test
    void pickingListRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(get(PICKING_ROUTE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(pickingService);
    }

    @Test
    void pickingCreateRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(post(PICKING_ROUTE)
                        .contentType("application/json")
                        .content("""
                                {
                                  "shipmentPublicId":"shipment-public-id",
                                  "taskNumber":"PICK-001"
                                }
                                """))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(pickingService);
    }

    @Test
    void putawayListRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(get(PUTAWAY_ROUTE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(putawayService);
    }

    @Test
    void putawayCreateRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(post(PUTAWAY_ROUTE)
                        .contentType("application/json")
                        .content("""
                                {
                                  "receiptPublicId":"receipt-public-id",
                                  "taskNumber":"PUT-001",
                                  "lines":[{
                                    "receiptLinePublicId":"receipt-line-public-id",
                                    "destinationLocationPublicId":"location-public-id",
                                    "plannedQty":1
                                  }]
                                }
                                """))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(putawayService);
    }

    private static final String PICKING_CONFIRM_BODY = """
            {"requestId":"8f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f51",
             "quantity":1,"stagingLocationPublicId":"staging-id","serialPublicIds":[],"notes":"test"}
            """;
    private static final String PUTAWAY_CONFIRM_BODY = """
            {"requestId":"9f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f52",
             "confirmedQty":1,"serialPublicIds":[],"notes":"test"}
            """;
    private static final String SHIPPING_BODY = """
            {"requestId":"af6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f53","trackingNumber":"TRACK-001"}
            """;

    private static final WmsAuthenticatedPrincipal PRINCIPAL = new WmsAuthenticatedPrincipal(
            "user-public-id", 20L, "tenant-public-id", 30L, "membership-public-id", 1L,
            Set.of("WMS_PICKING_CONFIRM", "WMS_PUTAWAY_CONFIRM",
                    "WMS_SHIPPING_SHIP", "WMS_INVENTORY_ADJUSTMENT_POST"));

    private void authenticate() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-access-token")
                .header("alg", "RS256")
                .subject("user-public-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("mid", "membership-public-id")
                .claim("token_use", "access")
                .claim("cv", 1L)
                .build();
        when(accessJwtDecoder.decode("test-access-token")).thenReturn(jwt);
        when(authenticationConverter.convert(any(Jwt.class))).thenReturn(
                new WmsJwtAuthenticationToken(PRINCIPAL, List.of(
                        new SimpleGrantedAuthority("PERM_WMS_PICKING_CONFIRM"),
                        new SimpleGrantedAuthority("PERM_WMS_PUTAWAY_CONFIRM"),
                        new SimpleGrantedAuthority("PERM_WMS_SHIPPING_SHIP"),
                        new SimpleGrantedAuthority("PERM_WMS_INVENTORY_ADJUSTMENT_POST"))));
    }

    @Test
    void highRiskPickingPutawayShippingAndAdjustmentCommandsRequireAuthentication() throws Exception {
        mockMvc.perform(post(PICKING_ROUTE + "/task-id/lines/1/confirm")
                        .contentType(APPLICATION_JSON).content(PICKING_CONFIRM_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(PUTAWAY_ROUTE + "/task-id/lines/line-id/confirm")
                        .contentType(APPLICATION_JSON).content(PUTAWAY_CONFIRM_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/wms/v1/tenants/current/shipping/shipment-id/ship")
                        .contentType(APPLICATION_JSON).content(SHIPPING_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory-adjustments/adjustment-id/post"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(pickingService, putawayService, shippingService, adjustmentService);
    }

    @Test
    void authenticatedHighRiskCommandsForwardTheResolvedPrincipalAndMappedArguments() throws Exception {
        authenticate();
        when(pickingService.confirm(eq(PRINCIPAL), eq("task-id"), eq(1), any()))
                .thenReturn(Map.of("status", "PICKED"));
        when(putawayService.confirm(eq(PRINCIPAL), eq("task-id"), eq("line-id"), any()))
                .thenReturn(Map.of("status", "COMPLETED"));
        when(shippingService.ship(eq(PRINCIPAL), eq("shipment-id"), any()))
                .thenReturn(Map.of("status", "SHIPPED"));
        when(adjustmentService.post(eq(PRINCIPAL), eq("adjustment-id")))
                .thenReturn(Map.of("status", "POSTED"));

        mockMvc.perform(post(PICKING_ROUTE + "/task-id/lines/1/confirm")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(PICKING_CONFIRM_BODY))
                .andExpect(status().isOk());
        mockMvc.perform(post(PUTAWAY_ROUTE + "/task-id/lines/line-id/confirm")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(PUTAWAY_CONFIRM_BODY))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/wms/v1/tenants/current/shipping/shipment-id/ship")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(SHIPPING_BODY))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory-adjustments/adjustment-id/post")
                        .header("Authorization", "Bearer test-access-token"))
                .andExpect(status().isOk());

        ArgumentCaptor<com.zirocraft.zirologistics.wms.picking.application.WmsPickingManagementService.ConfirmPickingCommand>
                pickingCommand = ArgumentCaptor.forClass(
                        com.zirocraft.zirologistics.wms.picking.application.WmsPickingManagementService.ConfirmPickingCommand.class);
        verify(pickingService).confirm(eq(PRINCIPAL), eq("task-id"), eq(1), pickingCommand.capture());
        assertEquals(UUID.fromString("8f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f51"), pickingCommand.getValue().requestId());
        assertEquals(new BigDecimal("1"), pickingCommand.getValue().quantity());
        assertEquals("staging-id", pickingCommand.getValue().stagingLocationPublicId());
        assertEquals(List.of(), pickingCommand.getValue().serialPublicIds());
        assertEquals("test", pickingCommand.getValue().notes());

        ArgumentCaptor<com.zirocraft.zirologistics.wms.putaway.application.WmsPutawayManagementService.ConfirmPutawayCommand>
                putawayCommand = ArgumentCaptor.forClass(
                        com.zirocraft.zirologistics.wms.putaway.application.WmsPutawayManagementService.ConfirmPutawayCommand.class);
        verify(putawayService).confirm(eq(PRINCIPAL), eq("task-id"), eq("line-id"), putawayCommand.capture());
        assertEquals(UUID.fromString("9f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f52"), putawayCommand.getValue().requestId());
        assertEquals(new BigDecimal("1"), putawayCommand.getValue().confirmedQty());
        assertEquals(List.of(), putawayCommand.getValue().serialPublicIds());
        assertEquals("test", putawayCommand.getValue().notes());

        ArgumentCaptor<com.zirocraft.zirologistics.wms.shipping.application.WmsShippingManagementService.ShipCommand>
                shipCommand = ArgumentCaptor.forClass(
                        com.zirocraft.zirologistics.wms.shipping.application.WmsShippingManagementService.ShipCommand.class);
        verify(shippingService).ship(eq(PRINCIPAL), eq("shipment-id"), shipCommand.capture());
        assertEquals(UUID.fromString("af6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f53"), shipCommand.getValue().requestId());
        assertEquals("TRACK-001", shipCommand.getValue().trackingNumber());
        verify(adjustmentService).post(PRINCIPAL, "adjustment-id");
    }

    @Test
    void highRiskCommandPermissionDenialsMapToForbidden() throws Exception {
        authenticate();
        AccessDeniedException denied = new AccessDeniedException("missing persisted permission");
        when(pickingService.confirm(eq(PRINCIPAL), eq("task-id"), eq(1), any())).thenThrow(denied);
        when(putawayService.confirm(eq(PRINCIPAL), eq("task-id"), eq("line-id"), any())).thenThrow(denied);
        when(shippingService.ship(eq(PRINCIPAL), eq("shipment-id"), any())).thenThrow(denied);
        when(adjustmentService.post(eq(PRINCIPAL), eq("adjustment-id"))).thenThrow(denied);

        mockMvc.perform(post(PICKING_ROUTE + "/task-id/lines/1/confirm")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(PICKING_CONFIRM_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(PUTAWAY_ROUTE + "/task-id/lines/line-id/confirm")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(PUTAWAY_CONFIRM_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/wms/v1/tenants/current/shipping/shipment-id/ship")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType(APPLICATION_JSON).content(SHIPPING_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory-adjustments/adjustment-id/post")
                        .header("Authorization", "Bearer test-access-token"))
                .andExpect(status().isForbidden());
    }
}
