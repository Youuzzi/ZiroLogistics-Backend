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

    private static final String CONFIRMATION_ID = "8f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f51";
    private static final String MANUAL_TASK_BODY = """
            {"warehousePublicId":"warehouse-id","priority":"NORMAL","notes":"test","lines":[
              {"itemPublicId":"item-id","sourceLocationPublicId":"source-id",
               "destinationLocationPublicId":"destination-id","quantity":1}
            ]}
            """;

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] mutationRequests() {
        return new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] {
                post(TASKS).contentType(APPLICATION_JSON).content(MANUAL_TASK_BODY),
                post(TASKS + "/task-id/release").contentType(APPLICATION_JSON)
                        .content("""{"version":1}"""),
                post(TASKS + "/task-id/assign").contentType(APPLICATION_JSON)
                        .content("""{"version":1,"assigneeMembershipPublicId":"target-membership"}"""),
                post(TASKS + "/task-id/start").contentType(APPLICATION_JSON)
                        .content("""{"version":1}"""),
                post(TASKS + "/task-id/confirm").contentType(APPLICATION_JSON)
                        .content("""{"requestId":"8f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f51","lineNumber":1,"quantity":1}"""),
                post(TASKS + "/task-id/cancel").contentType(APPLICATION_JSON)
                        .content("""{"version":1,"reason":"operator correction"}"""),
                post("/api/wms/v1/tenants/current/replenishment-confirmations/" + CONFIRMATION_ID + "/reverse")
                        .contentType(APPLICATION_JSON)
                        .content("""{"requestId":"9f6b4b2d-0c15-4f13-9d2b-1c6a9d0e7f52","notes":"reversal"}""")
        };
    }

    @Test
    void everyTaskMutationAndReversalRequiresAuthentication() throws Exception {
        for (var request : mutationRequests()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(taskService);
    }

    @Test
    void authenticatedMutationRoutesForwardTheResolvedPrincipalToEachServiceMethod() throws Exception {
        authenticate();
        for (var request : mutationRequests()) {
            mockMvc.perform(request.header("Authorization", "Bearer test-access-token"))
                    .andExpect(status().isOk());
        }

        verify(taskService).createManual(org.mockito.ArgumentMatchers.eq(principal), any());
        verify(taskService).release(principal, "task-id", 1L);
        verify(taskService).assign(principal, "task-id", 1L, "target-membership");
        verify(taskService).start(principal, "task-id", 1L);
        verify(taskService).confirm(org.mockito.ArgumentMatchers.eq(principal),
                org.mockito.ArgumentMatchers.eq("task-id"), any(WmsReplenishmentTaskService.ConfirmCommand.class));
        verify(taskService).cancel(principal, "task-id", 1L, "operator correction");
        verify(taskService).reverse(org.mockito.ArgumentMatchers.eq(principal),
                org.mockito.ArgumentMatchers.eq(CONFIRMATION_ID), any(WmsReplenishmentTaskService.ReverseCommand.class));
    }

    @Test
    void permissionDenialFromEveryMutationServiceMethodMapsToForbidden() throws Exception {
        authenticate();
        AccessDeniedException denied = new AccessDeniedException("missing live permission");
        when(taskService.createManual(org.mockito.ArgumentMatchers.eq(principal), any())).thenThrow(denied);
        when(taskService.release(principal, "task-id", 1L)).thenThrow(denied);
        when(taskService.assign(principal, "task-id", 1L, "target-membership")).thenThrow(denied);
        when(taskService.start(principal, "task-id", 1L)).thenThrow(denied);
        when(taskService.confirm(org.mockito.ArgumentMatchers.eq(principal),
                org.mockito.ArgumentMatchers.eq("task-id"), any(WmsReplenishmentTaskService.ConfirmCommand.class)))
                .thenThrow(denied);
        when(taskService.cancel(principal, "task-id", 1L, "operator correction")).thenThrow(denied);
        when(taskService.reverse(org.mockito.ArgumentMatchers.eq(principal),
                org.mockito.ArgumentMatchers.eq(CONFIRMATION_ID), any(WmsReplenishmentTaskService.ReverseCommand.class)))
                .thenThrow(denied);

        for (var request : mutationRequests()) {
            mockMvc.perform(request.header("Authorization", "Bearer test-access-token"))
                    .andExpect(status().isForbidden());
        }
    }

}
