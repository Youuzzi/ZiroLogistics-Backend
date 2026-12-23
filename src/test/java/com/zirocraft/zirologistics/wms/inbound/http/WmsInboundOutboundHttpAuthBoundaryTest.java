package com.zirocraft.zirologistics.wms.inbound.http;

import com.zirocraft.zirologistics.wms.inbound.application.WmsInboundReceivingService;
import com.zirocraft.zirologistics.wms.outbound.application.WmsOutboundShipmentService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.ArgumentCaptor;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;
import com.zirocraft.zirologistics.wms.outbound.http.WmsOutboundShipmentController;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.mockito.Mockito.verifyNoInteractions;
import org.springframework.http.MediaType;

@WebMvcTest(controllers = {WmsInboundReceivingController.class, WmsOutboundShipmentController.class})
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsInboundReceivingController.class,
        WmsOutboundShipmentController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {"wms.security.jwt.enabled=true","wms.security.http.auth-endpoints-enabled=false"})
class WmsInboundOutboundHttpAuthBoundaryTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockitoBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockitoBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockitoBean WmsInboundReceivingService inboundService;
    @MockitoBean WmsOutboundShipmentService outboundService;

    @Test void inboundReceiptListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/inbound-receipts"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(inboundService);
    }
    @Test void inboundReceiptCreateRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/inbound-receipts")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(inboundService);
    }
    @Test void inboundReceiptPostingRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/inbound-receipts/receipt-id/post")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(inboundService);
    }
    @Test void authenticatedOutboundAllocationForwardsPrincipalAndMappedCommand() throws Exception {
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());
        when(outboundService.allocate(eq(principal), eq("shipment-a"), eq("line-a"),
                any(WmsOutboundShipmentService.AllocationCommand.class)))
                .thenReturn(Map.of("allocationId", "allocation-a"));

        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments/shipment-a/lines/line-a/allocations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"locationPublicId\":\"location-a\",\"quantity\":1.5,\"serialPublicIds\":[]}]}")
                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))
                .andExpect(status().isOk());

        ArgumentCaptor<WmsOutboundShipmentService.AllocationCommand> command =
                ArgumentCaptor.forClass(WmsOutboundShipmentService.AllocationCommand.class);
        verify(outboundService).allocate(eq(principal), eq("shipment-a"), eq("line-a"), command.capture());
        assertEquals("location-a", command.getValue().allocations().get(0).locationPublicId());
        assertEquals(new java.math.BigDecimal("1.5"), command.getValue().allocations().get(0).quantity());
        assertEquals(List.of(), command.getValue().allocations().get(0).serialPublicIds());
    }

    @Test void authenticatedOutboundAllocationPermissionDenialMapsToForbidden() throws Exception {
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());
        when(outboundService.allocate(eq(principal), eq("shipment-a"), eq("line-a"),
                any(WmsOutboundShipmentService.AllocationCommand.class)))
                .thenThrow(new AccessDeniedException("permission denied"));

        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments/shipment-a/lines/line-a/allocations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"locationPublicId\":\"location-a\",\"quantity\":1.5,\"serialPublicIds\":[]}]}")
                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))
                .andExpect(status().isForbidden());
        verify(outboundService).allocate(eq(principal), eq("shipment-a"), eq("line-a"),
                any(WmsOutboundShipmentService.AllocationCommand.class));
    }

    @Test void outboundShipmentListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/outbound-shipments"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(outboundService);
    }
    @Test void outboundShipmentCreateRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(outboundService);
    }
    @Test void outboundShipmentAllocationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments/shipment-id/lines/line-id/allocations")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(outboundService);
    }
}