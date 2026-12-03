package com.zirocraft.zirologistics.wms.replenishment.http;

import com.zirocraft.zirologistics.wms.replenishment.application.WmsReplenishmentPlanningService;
import com.zirocraft.zirologistics.wms.replenishment.application.WmsReplenishmentTaskService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationToken;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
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
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {WmsReplenishmentPlanningController.class, WmsReplenishmentTaskController.class})
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsReplenishmentPlanningController.class,
        WmsReplenishmentTaskController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {"wms.security.jwt.enabled=true","wms.security.http.auth-endpoints-enabled=false"})
class WmsReplenishmentHttpBoundaryTest {
    private static final String TASKS = "/api/wms/v1/tenants/current/replenishment-tasks";

    @Autowired MockMvc mockMvc;
    @MockBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockBean WmsReplenishmentPlanningService planningService;
    @MockBean WmsReplenishmentTaskService taskService;

    private final WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
            "user-public-id", 20L, "tenant-public-id", 30L, "membership-public-id", 1L,
            Set.of("WMS_REPLENISHMENT_READ"));

    private void authenticate() {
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
                .thenReturn(new WmsJwtAuthenticationToken(principal,
                        List.of(new SimpleGrantedAuthority("PERM_WMS_REPLENISHMENT_READ"))));
    }

    @Test void rulesListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/replenishment-rules"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(planningService);
    }

    @Test void rulesDetailRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/wms/v1/tenants/current/replenishment-rules/rule-id"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(planningService);
    }

    @Test void tasksListRequiresAuthentication() throws Exception {
        mockMvc.perform(get(TASKS)).andExpect(status().isUnauthorized());
        verifyNoInteractions(taskService);
    }

    @Test void taskDetailRequiresAuthentication() throws Exception {
        mockMvc.perform(get(TASKS + "/task-id")).andExpect(status().isUnauthorized());
        verifyNoInteractions(taskService);
    }

    @Test
    void authenticatedTaskListForwardsResolvedWmsPrincipalToApplicationService() throws Exception {
        authenticate();
        when(taskService.list(principal)).thenReturn(List.of());

        mockMvc.perform(get(TASKS).header("Authorization", "Bearer test-access-token"))
                .andExpect(status().isOk());

        verify(taskService).list(principal);
    }

    @Test
    void authenticatedTaskListMapsApplicationPermissionDenialToForbidden() throws Exception {
        authenticate();
        when(taskService.list(principal)).thenThrow(new AccessDeniedException("missing permission"));

        mockMvc.perform(get(TASKS).header("Authorization", "Bearer test-access-token"))
                .andExpect(status().isForbidden());

        verify(taskService).list(principal);
    }
}
