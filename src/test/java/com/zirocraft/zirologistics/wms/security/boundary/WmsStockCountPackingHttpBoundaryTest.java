package com.zirocraft.zirologistics.wms.security.boundary;

import com.zirocraft.zirologistics.wms.packing.application.WmsPackingManagementService;
import com.zirocraft.zirologistics.wms.packing.http.WmsPackingManagementController;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationToken;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import com.zirocraft.zirologistics.wms.stockcount.application.WmsStockCountManagementService;
import com.zirocraft.zirologistics.wms.stockcount.http.WmsStockCountManagementController;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        WmsStockCountManagementController.class,
        WmsPackingManagementController.class
})
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsStockCountManagementController.class,
        WmsPackingManagementController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {
        "wms.security.jwt.enabled=true",
        "wms.security.http.auth-endpoints-enabled=false"
})
@Tag("adversarial")
class WmsStockCountPackingHttpBoundaryTest {
    private static final String STOCK_COUNT_ROUTE = "/api/wms/v1/tenants/current/stock-counts";
    private static final String PACKING_ROUTE = "/api/wms/v1/tenants/current/packing-sessions";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(name = "wmsAccessJwtDecoder")
    private JwtDecoder accessJwtDecoder;
    @MockitoBean(name = "wmsTenantSelectionJwtDecoder")
    private JwtDecoder tenantSelectionDecoder;
    @MockitoBean
    private WmsJwtAuthenticationConverter authenticationConverter;
    @MockitoBean
    private WmsStockCountManagementService stockCountService;
    @MockitoBean
    private WmsPackingManagementService packingService;

    @Test
    void stockCountListRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(get(STOCK_COUNT_ROUTE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(stockCountService);
    }

    @Test
    void stockCountCreateRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(post(STOCK_COUNT_ROUTE)
                        .contentType("application/json")
                        .content("""
                                {
                                  "warehousePublicId":"warehouse-public-id",
                                  "documentNumber":"COUNT-001",
                                  "countType":"FULL",
                                  "countMode":"BLIND",
                                  "locationPublicIds":["location-public-id"]
                                }
                                """))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(stockCountService);
    }

    private static final String COUNT_ID = "count-public-id";
    private static final String LINE_ID = "count-line-public-id";
    private static final String CREATE_COUNT_BODY = """
            {
              "warehousePublicId":"warehouse-public-id",
              "documentNumber":"COUNT-001",
              "countType":"FULL_COUNT",
              "countMode":"BLIND",
              "locationPublicIds":["location-public-id"]
            }
            """;

    private final WmsAuthenticatedPrincipal authenticatedPrincipal = new WmsAuthenticatedPrincipal(
            "user-public-id", 20L, "tenant-public-id", 30L, "membership-public-id", 1L,
            Set.of("WMS_STOCK_COUNT_READ"));

    private void authenticateStockCountPrincipal() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-access-token")
                .header("alg", "RS256")
                .subject("user-public-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("mid", "membership-public-id")
                .claim("token_use", "access")
                .claim("cv", 1)
                .build();
        when(accessJwtDecoder.decode("test-access-token")).thenReturn(jwt);
        when(authenticationConverter.convert(any(Jwt.class)))
                .thenReturn(new WmsJwtAuthenticationToken(authenticatedPrincipal,
                        List.of(new SimpleGrantedAuthority("PERM_WMS_STOCK_COUNT_READ"))));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] stockCountMutationRequests() {
        return new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] {
                post(STOCK_COUNT_ROUTE).contentType("application/json").content(CREATE_COUNT_BODY),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/plan"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/start"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/lines").contentType("application/json")
                        .content("{\"locationPublicId\":\"location-public-id\",\"itemPublicId\":\"item-public-id\",\"stockStatus\":\"AVAILABLE\"}"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/lines/" + LINE_ID + "/results")
                        .contentType("application/json").content("{\"countedQty\":2,\"serialPublicIds\":[],\"notes\":\"counted\"}"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/submit"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/lines/" + LINE_ID + "/review"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/approve"),
                post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/cancel")
        };
    }

    @Test
    void everyStockCountWorkflowMutationRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        for (var request : stockCountMutationRequests()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(stockCountService);
    }

    @Test
    void authenticatedStockCountMutationsForwardTheResolvedPrincipalAndCommands() throws Exception {
        authenticateStockCountPrincipal();
        when(stockCountService.create(eq(authenticatedPrincipal), any(WmsStockCountManagementService.CreateCountCommand.class)))
                .thenReturn(Map.of());
        when(stockCountService.plan(authenticatedPrincipal, COUNT_ID)).thenReturn(Map.of());
        when(stockCountService.start(authenticatedPrincipal, COUNT_ID)).thenReturn(Map.of());
        when(stockCountService.addLine(eq(authenticatedPrincipal), eq(COUNT_ID),
                any(WmsStockCountManagementService.AddCountLineCommand.class))).thenReturn(Map.of());
        when(stockCountService.recordResult(eq(authenticatedPrincipal), eq(COUNT_ID), eq(LINE_ID),
                any(WmsStockCountManagementService.RecordCountResultCommand.class))).thenReturn(Map.of());
        when(stockCountService.submit(authenticatedPrincipal, COUNT_ID)).thenReturn(Map.of());
        when(stockCountService.reviewLine(authenticatedPrincipal, COUNT_ID, LINE_ID)).thenReturn(Map.of());
        when(stockCountService.approve(authenticatedPrincipal, COUNT_ID)).thenReturn(Map.of());
        when(stockCountService.cancel(authenticatedPrincipal, COUNT_ID)).thenReturn(Map.of());

        for (var request : stockCountMutationRequests()) {
            mockMvc.perform(request.header("Authorization", "Bearer test-access-token"))
                    .andExpect(status().isOk());
        }

        verify(stockCountService).create(eq(authenticatedPrincipal), any(WmsStockCountManagementService.CreateCountCommand.class));
        verify(stockCountService).plan(authenticatedPrincipal, COUNT_ID);
        verify(stockCountService).start(authenticatedPrincipal, COUNT_ID);
        verify(stockCountService).addLine(eq(authenticatedPrincipal), eq(COUNT_ID),
                any(WmsStockCountManagementService.AddCountLineCommand.class));
        verify(stockCountService).recordResult(eq(authenticatedPrincipal), eq(COUNT_ID), eq(LINE_ID),
                any(WmsStockCountManagementService.RecordCountResultCommand.class));
        verify(stockCountService).submit(authenticatedPrincipal, COUNT_ID);
        verify(stockCountService).reviewLine(authenticatedPrincipal, COUNT_ID, LINE_ID);
        verify(stockCountService).approve(authenticatedPrincipal, COUNT_ID);
        verify(stockCountService).cancel(authenticatedPrincipal, COUNT_ID);
    }

    @Test
    void permissionDenialFromEveryStockCountMutationMapsToForbidden() throws Exception {
        authenticateStockCountPrincipal();
        AccessDeniedException denied = new AccessDeniedException("missing live permission");
        when(stockCountService.create(eq(authenticatedPrincipal), any(WmsStockCountManagementService.CreateCountCommand.class))).thenThrow(denied);
        when(stockCountService.plan(authenticatedPrincipal, COUNT_ID)).thenThrow(denied);
        when(stockCountService.start(authenticatedPrincipal, COUNT_ID)).thenThrow(denied);
        when(stockCountService.addLine(eq(authenticatedPrincipal), eq(COUNT_ID),
                any(WmsStockCountManagementService.AddCountLineCommand.class))).thenThrow(denied);
        when(stockCountService.recordResult(eq(authenticatedPrincipal), eq(COUNT_ID), eq(LINE_ID),
                any(WmsStockCountManagementService.RecordCountResultCommand.class))).thenThrow(denied);
        when(stockCountService.submit(authenticatedPrincipal, COUNT_ID)).thenThrow(denied);
        when(stockCountService.reviewLine(authenticatedPrincipal, COUNT_ID, LINE_ID)).thenThrow(denied);
        when(stockCountService.approve(authenticatedPrincipal, COUNT_ID)).thenThrow(denied);
        when(stockCountService.cancel(authenticatedPrincipal, COUNT_ID)).thenThrow(denied);

        for (var request : stockCountMutationRequests()) {
            mockMvc.perform(request.header("Authorization", "Bearer test-access-token"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void invalidStockCountCommandDtosAreRejectedBeforeServiceInvocation() throws Exception {
        authenticateStockCountPrincipal();

        mockMvc.perform(post(STOCK_COUNT_ROUTE).header("Authorization", "Bearer test-access-token")
                        .contentType("application/json")
                        .content("{\"warehousePublicId\":\"warehouse-public-id\",\"documentNumber\":\"COUNT-002\",\"countType\":\"FULL_COUNT\",\"countMode\":\"BLIND\",\"locationPublicIds\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/lines")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType("application/json")
                        .content("{\"locationPublicId\":\"location-public-id\",\"itemPublicId\":\"item-public-id\",\"stockStatus\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(STOCK_COUNT_ROUTE + "/" + COUNT_ID + "/lines/" + LINE_ID + "/results")
                        .header("Authorization", "Bearer test-access-token")
                        .contentType("application/json")
                        .content("{\"countedQty\":-1,\"serialPublicIds\":[]}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(stockCountService);
    }

    @Test
    void packingListRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(get(PACKING_ROUTE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(packingService);
    }

    @Test
    void packingCreateRequiresAuthenticationAndDoesNotInvokeService() throws Exception {
        mockMvc.perform(post(PACKING_ROUTE)
                        .contentType("application/json")
                        .content("""
                                {
                                  "shipmentPublicId":"shipment-public-id",
                                  "packingNumber":"PACK-001"
                                }
                                """))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(packingService);
    }
}
