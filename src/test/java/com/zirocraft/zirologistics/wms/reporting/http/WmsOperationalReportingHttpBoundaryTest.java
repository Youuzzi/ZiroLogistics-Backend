package com.zirocraft.zirologistics.wms.reporting.http;

import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import com.zirocraft.zirologistics.wms.reporting.application.WmsOperationalReportingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.List;
import java.util.Map;
import java.util.Set;

@WebMvcTest(controllers = WmsOperationalReportingController.class)
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsOperationalReportingController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {"wms.security.jwt.enabled=true","wms.security.http.auth-endpoints-enabled=false"})
class WmsOperationalReportingHttpBoundaryTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockitoBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockitoBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockitoBean WmsOperationalReportingService service;

    @Test void operationalSummaryRequiresAuthenticationAndNeverCallsService() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/reports/operational-summary"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void authenticatedOperationalSummaryMapsPersistedPermissionDenialToForbidden() throws Exception {
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());
        when(service.operationalSummary(principal)).thenThrow(new AccessDeniedException("permission denied"));

        mockMvc.perform(get("/api/wms/v1/tenants/current/reports/operational-summary")
                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))
                .andExpect(status().isForbidden());

        verify(service).operationalSummary(principal);
    }

    @Test void authenticatedOperationalSummaryForwardsTheResolvedTenantPrincipalToService() throws Exception {
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 11L, "tenant-public-id", 21L, "membership-public-id", Set.of());
        Map<String, Object> response = Map.of(
                "scope", "ALL_TENANT_DOCUMENTS_CURRENT_STATUS",
                "inventoryPosition", Map.of("onHandQty", "12.000"),
                "generatedAt", "2026-12-01T20:00:00Z");
        when(service.operationalSummary(principal)).thenReturn(response);

        mockMvc.perform(get("/api/wms/v1/tenants/current/reports/operational-summary")
                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.scope").value("ALL_TENANT_DOCUMENTS_CURRENT_STATUS"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.inventoryPosition.onHandQty").value("12.000"));

        verify(service).operationalSummary(principal);
    }

}
