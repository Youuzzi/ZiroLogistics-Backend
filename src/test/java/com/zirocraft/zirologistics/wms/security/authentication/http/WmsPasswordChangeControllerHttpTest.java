package com.zirocraft.zirologistics.wms.security.authentication.http;

import com.zirocraft.zirologistics.wms.identity.application.WmsPasswordManagementService;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationToken;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.time.Instant;
import java.util.Set;
import java.util.List;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = WmsPasswordChangeController.class)
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsPasswordChangeController.class,
        WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {
        "wms.security.jwt.enabled=true",
        "wms.security.http.auth-endpoints-enabled=false"
})
class WmsPasswordChangeControllerHttpTest {

    private static final String ROUTE = "/api/wms/v1/auth/password-changes";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @MockitoBean(name = "wmsAccessJwtDecoder")
    private JwtDecoder accessJwtDecoder;

    @MockitoBean
    private WmsJwtAuthenticationConverter authenticationConverter;

    @MockitoBean
    private WmsPasswordManagementService passwordManagement;

    @Test
    void passwordChangeRouteRemainsRegisteredWhenAnonymousAuthEndpointsAreDisabled() {
        boolean registered = handlerMapping.getHandlerMethods().keySet().stream()
                .anyMatch(mapping -> mapping.getMethodsCondition().getMethods().contains(RequestMethod.POST)
                        && mapping.getPatternValues().contains(ROUTE));

        assertThat(registered).isTrue();
    }

    @Test
    void authenticatedWmsPrincipalCanChangePassword() throws Exception {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("valid-access-token")
                .header("alg", "RS256")
                .subject("user-public-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("mid", "membership-public-id")
                .claim("token_use", "access")
                .claim("cv", 0L)
                .build();
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 10L, "tenant-public-id", 20L,
                "membership-public-id", 0L, Set.of("IDENTITY_PASSWORD_CHANGE"));
        when(accessJwtDecoder.decode("valid-access-token")).thenReturn(jwt);
        when(authenticationConverter.convert(any(Jwt.class))).thenReturn(
                new WmsJwtAuthenticationToken(principal, List.of(
                        new SimpleGrantedAuthority("PERM_IDENTITY_PASSWORD_CHANGE"))));

        mockMvc.perform(post(ROUTE)
                        .header("Authorization", "Bearer valid-access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"CurrentPassword123","newPassword":"NewPassword456"}
                                """))
                .andExpect(status().isNoContent());

        verify(passwordManagement).changePassword(
                "user-public-id", "CurrentPassword123", "NewPassword456");
    }

    @Test
    void invalidPasswordChangePayloadIsRejectedBeforeServiceInvocation() throws Exception {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("valid-access-token")
                .header("alg", "RS256")
                .subject("user-public-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("mid", "membership-public-id")
                .claim("token_use", "access")
                .claim("cv", 0L)
                .build();
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-public-id", 10L, "tenant-public-id", 20L,
                "membership-public-id", 0L, Set.of("IDENTITY_PASSWORD_CHANGE"));
        when(accessJwtDecoder.decode("valid-access-token")).thenReturn(jwt);
        when(authenticationConverter.convert(any(Jwt.class))).thenReturn(
                new WmsJwtAuthenticationToken(principal, List.of(
                        new SimpleGrantedAuthority("PERM_IDENTITY_PASSWORD_CHANGE"))));

        mockMvc.perform(post(ROUTE)
                        .header("Authorization", "Bearer valid-access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":" ","newPassword":""}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(passwordManagement);
    }

    @Test
    void passwordChangeStillRequiresAnAuthenticatedWmsAccessToken() throws Exception {
        mockMvc.perform(post(ROUTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"CurrentPassword123","newPassword":"NewPassword456"}
                                """))
                .andExpect(status().isUnauthorized());
    }
}
