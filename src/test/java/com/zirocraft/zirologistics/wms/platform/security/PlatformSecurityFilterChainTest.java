package com.zirocraft.zirologistics.wms.platform.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PlatformSecurityProbeController.class)
@ContextConfiguration(classes = PlatformSecurityTestApplication.class)
@Import({PlatformSecurityConfiguration.class, PlatformSecurityProbeController.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {
        "wms.platform.security.jwt.enabled=true",
        "wms.security.jwt.enabled=false"
})
class PlatformSecurityFilterChainTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(name = "platformJwtDecoder")
    private JwtDecoder platformJwtDecoder;

    @MockitoBean
    private PlatformJwtAuthenticationConverter platformAuthenticationConverter;

    @Test
    void requiresBearerAuthenticationOnEveryPlatformRoute() throws Exception {
        mockMvc.perform(get("/api/platform/v1/probe"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usesPlatformDecoderAndConverterForPlatformRoutes() throws Exception {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("platform-token")
                .header("alg", "RS256")
                .header("kid", "platform-key")
                .subject("operator-public-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("token_use", "platform_access")
                .claim("cv", 1L)
                .claim("mfa", true)
                .claim("mfa_at", now.getEpochSecond())
                .build();
        when(platformJwtDecoder.decode("platform-token")).thenReturn(jwt);
        when(platformAuthenticationConverter.convert(jwt))
                .thenReturn(org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                        .authenticated(new PlatformAuthenticatedPrincipal("operator-public-id"), null,
                                java.util.List.of()));

        mockMvc.perform(get("/api/platform/v1/probe").header("Authorization", "Bearer platform-token"))
                .andExpect(status().isOk());
    }

    @Test
    void platformMatcherDoesNotMakeTenantOrUnmatchedRoutesPublic() throws Exception {
        mockMvc.perform(get("/api/wms/v1/probe"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/unmatched/probe"))
                .andExpect(status().isForbidden());
    }

}