package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformOperatorRoleAdministrationService;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.platform.security.PlatformJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.platform.security.PlatformSecurityConfiguration;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportTenantMetadataReadService;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleApplicationService;
import com.zirocraft.zirologistics.wms.security.config.WmsCorsConfiguration;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = PlatformControlPlaneController.class)
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({PlatformSecurityConfiguration.class, WmsCorsConfiguration.class,
        PlatformControlPlaneController.class, PlatformControlPlaneExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {
        "wms.platform.security.jwt.enabled=true",
        "wms.security.cors.allowed-origins="
})
class PlatformControlPlaneHttpSecurityTest {
    private static final String TENANT_LIST = "/api/platform/v1/tenants";

    @Autowired MockMvc mockMvc;

    @MockBean(name = "platformJwtDecoder")
    JwtDecoder platformJwtDecoder;
    @MockBean
    PlatformJwtAuthenticationConverter platformAuthenticationConverter;
    @MockBean
    PlatformControlPlaneReadService reads;
    @MockBean
    PlatformOperatorRoleAdministrationService roles;
    @MockBean
    PlatformTenantLifecycleApplicationService lifecycle;
    @MockBean
    PlatformSupportGrantService grants;
    @MockBean
    PlatformSupportTenantMetadataReadService supportMetadata;

    @Test
    void platformRoutesRejectRequestsWithoutBearerAuthentication() throws Exception {
        mockMvc.perform(get(TENANT_LIST))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(reads);
    }

    @Test
    void tenantPrincipalCannotCrossIntoPlatformControlPlane() throws Exception {
        Jwt token = token("tenant-audience-token");
        when(platformJwtDecoder.decode("tenant-audience-token")).thenReturn(token);
        when(platformAuthenticationConverter.convert(any(Jwt.class)))
                .thenThrow(new OAuth2AuthenticationException(new OAuth2Error("invalid_token")));

        mockMvc.perform(get(TENANT_LIST).header("Authorization", "Bearer tenant-audience-token"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(reads);
    }

    @Test
    void platformPrincipalCanReachThePermissionGatedReadApplicationBoundary() throws Exception {
        Jwt token = token("platform-audience-token");
        when(platformJwtDecoder.decode("platform-audience-token")).thenReturn(token);
        PlatformAuthenticatedPrincipal platformPrincipal =
                new PlatformAuthenticatedPrincipal("operator-public-id", Instant.now());
        when(platformAuthenticationConverter.convert(any(Jwt.class)))
                .thenReturn(authenticated(platformPrincipal));
        when(reads.listTenants(0, 25, null)).thenReturn(Map.of(
                "items", List.of(Map.of("tenantCode", "TENANT-01")),
                "page", 0, "size", 25, "totalElements", 1L, "totalPages", 1L));

        mockMvc.perform(get(TENANT_LIST).header("Authorization", "Bearer platform-audience-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tenantCode").value("TENANT-01"));

        verify(reads).listTenants(0, 25, null);
    }


    @Test
    void platformOperatorCanReachOperatorInventoryReadEndpoint() throws Exception {
        Jwt token = token("platform-operator-read-token");
        when(platformJwtDecoder.decode("platform-operator-read-token")).thenReturn(token);
        PlatformAuthenticatedPrincipal principal =
                new PlatformAuthenticatedPrincipal("platform-operator-public-id", Instant.now());
        when(platformAuthenticationConverter.convert(any(Jwt.class))).thenReturn(authenticated(principal));
        when(reads.listOperators(0, 25, null)).thenReturn(Map.of(
                "items", List.of(Map.of("publicId", "operator-01", "maskedEmail", "r***@example.test")),
                "page", 0, "size", 25, "totalElements", 1L, "totalPages", 1L));

        mockMvc.perform(get("/api/platform/v1/operators")
                        .header("Authorization", "Bearer platform-operator-read-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].maskedEmail").value("r***@example.test"));

        verify(reads).listOperators(0, 25, null);
    }

    @Test
    void platformOperatorDetailRouteDelegatesCanonicalPathIdentity() throws Exception {
        Jwt token = token("platform-operator-detail-token");
        when(platformJwtDecoder.decode("platform-operator-detail-token")).thenReturn(token);
        PlatformAuthenticatedPrincipal principal =
                new PlatformAuthenticatedPrincipal("platform-operator-public-id", Instant.now());
        when(platformAuthenticationConverter.convert(any(Jwt.class))).thenReturn(authenticated(principal));
        when(reads.getTenant("tenant-public-id")).thenReturn(Map.of("tenantCode", "TENANT-02"));

        mockMvc.perform(get("/api/platform/v1/tenants/tenant-public-id")
                        .header("Authorization", "Bearer platform-operator-detail-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantCode").value("TENANT-02"));

        verify(reads).getTenant("tenant-public-id");
    }

    @Test
    void tenantPrincipalCannotInvokePlatformCommandEndpoints() throws Exception {
        Jwt token = token("tenant-audience-command-token");
        when(platformJwtDecoder.decode("tenant-audience-command-token")).thenReturn(token);
        when(platformAuthenticationConverter.convert(any(Jwt.class)))
                .thenThrow(new OAuth2AuthenticationException(new OAuth2Error("invalid_token")));

        String authorization = "Bearer tenant-audience-command-token";
        mockMvc.perform(post("/api/platform/v1/operators/operator-public-id/roles")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/platform/v1/tenants/tenant-public-id/lifecycle-transitions")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/platform/v1/support-grants")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(roles, lifecycle, grants);
    }


    @Test
    void invalidPlatformCommandDtosReturnBadRequestBeforeApplicationService() throws Exception {
        Jwt token = token("platform-invalid-command-dto-token");
        when(platformJwtDecoder.decode("platform-invalid-command-dto-token")).thenReturn(token);
        PlatformAuthenticatedPrincipal principal =
                new PlatformAuthenticatedPrincipal("platform-operator-public-id", Instant.now());
        when(platformAuthenticationConverter.convert(any(Jwt.class))).thenReturn(authenticated(principal));
        String authorization = "Bearer platform-invalid-command-dto-token";

        mockMvc.perform(post("/api/platform/v1/operators/operator-public-id/roles")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{\"roleCode\":\"invalid\",\"reason\":\"short\",\"operationRef\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(post("/api/platform/v1/tenants/tenant-public-id/lifecycle-transitions")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{\"action\":null,\"reason\":\"short\",\"operationRef\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(post("/api/platform/v1/support-grants")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{\"tenantPublicId\":\"\",\"purpose\":\"short\",\"operationRef\":\"\",\"scopes\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(delete("/api/platform/v1/operators/operator-public-id/roles/PLATFORM_SUPPORT")
                        .header("Authorization", authorization)
                        .contentType(APPLICATION_JSON)
                        .content("{\"reason\":\"short\",\"operationRef\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        for (String decision : List.of("approve", "reject", "revoke")) {
            mockMvc.perform(post("/api/platform/v1/support-grants/grant-public-id/" + decision)
                            .header("Authorization", authorization)
                            .contentType(APPLICATION_JSON)
                            .content("{\"reason\":\"short\",\"operationRef\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }

        verifyNoInteractions(roles, lifecycle, grants);
    }

    private static Jwt token(String value) {
        Instant now = Instant.now();
        return Jwt.withTokenValue(value)
                .header("alg", "RS256")
                .subject("token-subject")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .build();
    }

    private static AbstractAuthenticationToken authenticated(Object principal) {
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of());
    }
}
