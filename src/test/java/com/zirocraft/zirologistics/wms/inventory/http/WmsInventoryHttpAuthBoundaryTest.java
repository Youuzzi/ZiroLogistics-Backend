package com.zirocraft.zirologistics.wms.inventory.http;

import com.zirocraft.zirologistics.wms.inventory.application.WmsInventoryMasterDataService;
import com.zirocraft.zirologistics.wms.inventory.application.WmsInventoryPostingService;
import com.zirocraft.zirologistics.wms.inventory.application.WmsInventoryQueryService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.mockito.ArgumentCaptor;
import java.util.UUID;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

@WebMvcTest(controllers = {WmsInventoryController.class, WmsInventoryMasterDataController.class})
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsInventoryController.class,
        WmsInventoryMasterDataController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {"wms.security.jwt.enabled=true","wms.security.http.auth-endpoints-enabled=false"})
class WmsInventoryHttpAuthBoundaryTest {
    @Autowired MockMvc mockMvc;
    @Autowired RequestMappingHandlerMapping handlerMapping;
    @MockBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockBean WmsInventoryPostingService postingService;
    @MockBean WmsInventoryQueryService queryService;
    @MockBean WmsInventoryMasterDataService masterDataService;

    @Test
    void runtimeRegistryExposesAllTwentyOneInventoryMasterDataMappings() {
        List<Map.Entry<RequestMappingInfo, HandlerMethod>> mappings = handlerMapping.getHandlerMethods()
                .entrySet().stream()
                .filter(entry -> entry.getValue().getBeanType().equals(WmsInventoryMasterDataController.class))
                .toList();

        assertEquals(21, mappings.size(), "Every declared inventory master-data mapping must be registered");

        assertTrue(mappings.stream().anyMatch(entry ->
                entry.getValue().getMethod().getName().equals("lookupItem")
                        && entry.getKey().getPatternValues().contains(
                                "/api/wms/v1/tenants/current/items/lookup")),
                "The static item lookup mapping must exist in the effective Spring registry");
    }

    @Test void inventoryBalancesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/inventory/balances"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(queryService);
    }
    @Test void inventoryLedgerRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/inventory/ledger"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(queryService);
    }
    @Test void inventoryPostingRequiresAuthenticationAndDoesNotInvokePostingService() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory/postings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"2a8e5d0a-15b1-4a68-bcc1-0f0d9e8c0d10\",\"movementType\":\"RECEIPT\",\"legs\":[{}]}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(postingService);
    }
    @Test void itemListingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void categoryCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/item-categories")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void uomListingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/uoms"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void itemDetailRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items/item-public-id"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void itemUpdateRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/wms/v1/tenants/current/items/item-public-id")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void itemLookupRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items/lookup?identifierType=SKU&value=SKU-01"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }
    @Test void categoryListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/item-categories"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void authenticatedItemLookupUsesStaticLookupMappingAndResolvedPrincipal() throws Exception {
        WmsAuthenticatedPrincipal principal = principal();
        when(masterDataService.lookupItemByIdentifier(principal, "BARCODE", "893000000001"))
                .thenReturn(Map.of("publicId", "item-a", "sku", "SKU-A"));

        mockMvc.perform(get("/api/wms/v1/tenants/current/items/lookup")
                        .param("identifierType", "BARCODE")
                        .param("value", "893000000001")
                        .with(authentication(authenticated(principal))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.publicId")
                        .value("item-a"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.sku")
                        .value("SKU-A"));

        verify(masterDataService).lookupItemByIdentifier(principal, "BARCODE", "893000000001");
    }

    @Test void authenticatedNestedLotReadForwardsTheParentItemIdentifierAndPrincipal() throws Exception {
        WmsAuthenticatedPrincipal principal = principal();
        when(masterDataService.listLots(principal, "item-a", "ACTIVE"))
                .thenReturn(List.of(Map.of("publicId", "lot-a", "status", "ACTIVE")));

        mockMvc.perform(get("/api/wms/v1/tenants/current/items/item-a/lots")
                        .param("status", "ACTIVE")
                        .with(authentication(authenticated(principal))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].publicId")
                        .value("lot-a"));

        verify(masterDataService).listLots(principal, "item-a", "ACTIVE");
    }

    @Test void categoryUpdateRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/wms/v1/tenants/current/item-categories/category-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":0,\"category\":{\"code\":\"CAT-01\",\"name\":\"Category\"}}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void categoryStatusChangeRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/item-categories/category-a/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\",\"expectedVersion\":0}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void itemCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"SKU-01\",\"name\":\"Item\",\"baseUomCode\":\"EA\",\"trackingMethod\":\"NONE\",\"stockItem\":true,\"purchasable\":true,\"sellable\":true,\"minimumStock\":0}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void itemStatusChangeRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\",\"expectedVersion\":0}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void identifierListingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items/item-a/identifiers"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void identifierCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/identifiers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"BARCODE\",\"value\":\"893000000001\",\"primary\":true}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void identifierUpdateRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/wms/v1/tenants/current/items/item-a/identifiers/identifier-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"BARCODE\",\"value\":\"893000000002\",\"primary\":true}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void identifierRemovalRequiresAuthentication() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/wms/v1/tenants/current/items/item-a/identifiers/identifier-a"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void uomConversionListingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items/item-a/uom-conversions"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void uomConversionCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/uom-conversions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromUomCode\":\"EA\",\"toUomCode\":\"BOX\",\"factor\":12}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void uomConversionDeactivationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/uom-conversions/deactivate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromUomCode\":\"EA\",\"toUomCode\":\"BOX\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void lotListingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/items/item-a/lots"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void lotCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/lots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotNumber\":\"LOT-01\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void lotStatusChangeRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/tenants/current/items/item-a/lots/lot-a/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\",\"expectedVersion\":0}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(masterDataService);
    }

    @Test void authenticatedDirectPostingForwardsPrincipalAndMappedCommand() throws Exception {\n        WmsAuthenticatedPrincipal principal = principal();\n        UUID requestId = UUID.fromString("2a8e5d0a-15b1-4a68-bcc1-0f0d9e8c0d10");\n        when(postingService.post(eq(principal), any(WmsInventoryPostingService.PostingCommand.class)))\n                .thenReturn(Map.of("postingId", "posting-a"));\n\n        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory/postings")\n                        .contentType(MediaType.APPLICATION_JSON)\n                        .content("{\\\"requestId\\\":\\\"2a8e5d0a-15b1-4a68-bcc1-0f0d9e8c0d10\\\",\\\"movementType\\\":\\\"RECEIPT\\\",\\\"legs\\\":[{\\\"warehousePublicId\\\":\\\"warehouse-a\\\",\\\"locationPublicId\\\":\\\"location-a\\\",\\\"itemPublicId\\\":\\\"item-a\\\",\\\"quantity\\\":1.25}],\\\"notes\\\":\\\"http boundary\\\"}")\n                        .with(authentication(authenticated(principal))))\n                .andExpect(status().isOk());\n\n        ArgumentCaptor<WmsInventoryPostingService.PostingCommand> command =\n                ArgumentCaptor.forClass(WmsInventoryPostingService.PostingCommand.class);\n        verify(postingService).post(eq(principal), command.capture());\n        assertEquals(requestId, command.getValue().requestId());\n        assertEquals("RECEIPT", command.getValue().movementType());\n        assertEquals("warehouse-a", command.getValue().legs().get(0).warehousePublicId());\n        assertEquals(new java.math.BigDecimal("1.25"), command.getValue().legs().get(0).quantity());\n        assertEquals("http boundary", command.getValue().notes());\n    }\n\n    @Test void authenticatedDirectPostingPermissionDenialMapsToForbidden() throws Exception {\n        WmsAuthenticatedPrincipal principal = principal();\n        when(postingService.post(eq(principal), any(WmsInventoryPostingService.PostingCommand.class)))\n                .thenThrow(new AccessDeniedException("permission denied"));\n\n        mockMvc.perform(post("/api/wms/v1/tenants/current/inventory/postings")\n                        .contentType(MediaType.APPLICATION_JSON)\n                        .content("{\\\"requestId\\\":\\\"2a8e5d0a-15b1-4a68-bcc1-0f0d9e8c0d10\\\",\\\"movementType\\\":\\\"RECEIPT\\\",\\\"legs\\\":[{\\\"warehousePublicId\\\":\\\"warehouse-a\\\",\\\"locationPublicId\\\":\\\"location-a\\\",\\\"itemPublicId\\\":\\\"item-a\\\",\\\"quantity\\\":1.25}]}")\n                        .with(authentication(authenticated(principal))))\n                .andExpect(status().isForbidden());\n        verify(postingService).post(eq(principal), any(WmsInventoryPostingService.PostingCommand.class));\n    }\n\n    private static UsernamePasswordAuthenticationToken authenticated(WmsAuthenticatedPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, List.of());
    }

    private static WmsAuthenticatedPrincipal principal() {
        return new WmsAuthenticatedPrincipal(
                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());
    }

}