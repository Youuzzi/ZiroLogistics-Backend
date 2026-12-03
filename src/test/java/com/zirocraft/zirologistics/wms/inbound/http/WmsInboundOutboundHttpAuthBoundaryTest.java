package com.zirocraft.zirologistics.wms.inbound.http;

import com.zirocraft.zirologistics.wms.inbound.application.WmsInboundReceivingService;
import com.zirocraft.zirologistics.wms.outbound.application.WmsOutboundShipmentService;\nimport com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;\nimport org.springframework.security.access.AccessDeniedException;\nimport org.springframework.security.authentication.UsernamePasswordAuthenticationToken;\nimport static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;\nimport static org.mockito.Mockito.verify;\nimport static org.mockito.Mockito.when;\nimport static org.mockito.ArgumentMatchers.any;\nimport static org.mockito.ArgumentMatchers.eq;\nimport org.mockito.ArgumentCaptor;\nimport java.util.List;\nimport java.util.Map;\nimport java.util.Set;\nimport static org.junit.jupiter.api.Assertions.assertEquals;
import com.zirocraft.zirologistics.wms.outbound.http.WmsOutboundShipmentController;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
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
    @MockBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockBean WmsInboundReceivingService inboundService;
    @MockBean WmsOutboundShipmentService outboundService;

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
    @Test void authenticatedOutboundAllocationForwardsPrincipalAndMappedCommand() throws Exception {\n        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(\n                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());\n        when(outboundService.allocate(eq(principal), eq("shipment-a"), eq("line-a"),\n                any(WmsOutboundShipmentService.AllocationCommand.class)))\n                .thenReturn(Map.of("allocationId", "allocation-a"));\n\n        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments/shipment-a/lines/line-a/allocations")\n                        .contentType(MediaType.APPLICATION_JSON)\n                        .content("{\\\"allocations\\\":[{\\\"locationPublicId\\\":\\\"location-a\\\",\\\"quantity\\\":1.5,\\\"serialPublicIds\\\":[]}]}")\n                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))\n                .andExpect(status().isOk());\n\n        ArgumentCaptor<WmsOutboundShipmentService.AllocationCommand> command =\n                ArgumentCaptor.forClass(WmsOutboundShipmentService.AllocationCommand.class);\n        verify(outboundService).allocate(eq(principal), eq("shipment-a"), eq("line-a"), command.capture());\n        assertEquals("location-a", command.getValue().allocations().get(0).locationPublicId());\n        assertEquals(new java.math.BigDecimal("1.5"), command.getValue().allocations().get(0).quantity());\n        assertEquals(List.of(), command.getValue().allocations().get(0).serialPublicIds());\n    }\n\n    @Test void authenticatedOutboundAllocationPermissionDenialMapsToForbidden() throws Exception {\n        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(\n                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());\n        when(outboundService.allocate(eq(principal), eq("shipment-a"), eq("line-a"),\n                any(WmsOutboundShipmentService.AllocationCommand.class)))\n                .thenThrow(new AccessDeniedException("permission denied"));\n\n        mockMvc.perform(post("/api/wms/v1/tenants/current/outbound-shipments/shipment-a/lines/line-a/allocations")\n                        .contentType(MediaType.APPLICATION_JSON)\n                        .content("{\\\"allocations\\\":[{\\\"locationPublicId\\\":\\\"location-a\\\",\\\"quantity\\\":1.5,\\\"serialPublicIds\\\":[]}]}")\n                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))\n                .andExpect(status().isForbidden());\n        verify(outboundService).allocate(eq(principal), eq("shipment-a"), eq("line-a"),\n                any(WmsOutboundShipmentService.AllocationCommand.class));\n    }\n\n    @Test void outboundShipmentListRequiresAuthentication() throws Exception {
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