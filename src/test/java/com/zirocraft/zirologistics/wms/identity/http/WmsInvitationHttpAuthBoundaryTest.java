package com.zirocraft.zirologistics.wms.identity.http;

import com.zirocraft.zirologistics.wms.identity.application.WmsEmailOutboxEncryptionService;
import com.zirocraft.zirologistics.wms.identity.application.WmsInvitationAcceptanceService;
import com.zirocraft.zirologistics.wms.identity.application.WmsTenantInvitationService;
import com.zirocraft.zirologistics.wms.security.application.WmsJwtAuthenticationConverter;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import com.zirocraft.zirologistics.wms.security.config.WmsHttpSecurityTestApplication;
import com.zirocraft.zirologistics.wms.security.config.WmsSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

@WebMvcTest(controllers = WmsInvitationController.class)
@ContextConfiguration(classes = WmsHttpSecurityTestApplication.class)
@Import({WmsSecurityConfiguration.class, WmsInvitationController.class, WmsAuthenticationExceptionHandler.class})
@ActiveProfiles("wms")
@TestPropertySource(properties = {"wms.security.jwt.enabled=true","wms.security.http.auth-endpoints-enabled=true"})
class WmsInvitationHttpAuthBoundaryTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean(name="wmsAccessJwtDecoder") JwtDecoder accessJwtDecoder;
    @MockitoBean(name="wmsTenantSelectionJwtDecoder") JwtDecoder tenantSelectionDecoder;
    @MockitoBean WmsJwtAuthenticationConverter authenticationConverter;
    @MockitoBean WmsTenantInvitationService invitationService;
    @MockitoBean WmsInvitationAcceptanceService acceptanceService;
    @MockitoBean WmsEmailOutboxEncryptionService encryptionService;

    @Test void invitationIssuanceRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/invitations")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"member@example.test\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(invitationService);
    }
    @Test void existingAccountAcceptanceRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/wms/v1/invitations/existing-account-acceptances")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"actionToken\":\"opaque-token\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(acceptanceService);
    }

    @Test void publicNewUserAcceptanceRouteIsPermittedAndDelegatesTheSubmittedToken() throws Exception {
        mockMvc.perform(post("/api/wms/v1/invitations/acceptances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "actionToken":"opaque-invitation-token",
                                  "fullName":"New Tenant Member",
                                  "password":"A-Strong-Password-123!"
                                }
                                """))
                .andExpect(status().isNoContent());

        verify(acceptanceService).acceptForNewUser(
                "opaque-invitation-token", "New Tenant Member", "A-Strong-Password-123!");
    }

    @Test void existingAccountAcceptanceUsesAuthenticatedUserIdentity() throws Exception {
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(
                "user-a-public-id", 11L, "tenant-a-public-id", 21L, "membership-a-public-id", java.util.Set.of());

        mockMvc.perform(post("/api/wms/v1/invitations/existing-account-acceptances")
                        .with(authentication(new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionToken\":\"opaque-invitation-token\"}"))
                .andExpect(status().isNoContent());

        verify(acceptanceService).acceptForExistingUser("opaque-invitation-token", "user-a-public-id");
    }

    @Test void publicNewUserAcceptanceRejectsBlankActionTokenBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/wms/v1/invitations/acceptances")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "actionToken":" ",
                                  "fullName":"New Tenant Member",
                                  "password":"A-Strong-Password-123!"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(acceptanceService);
    }

}