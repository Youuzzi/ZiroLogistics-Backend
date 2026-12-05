package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformOperatorRoleAdministrationService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportTenantMetadataReadService;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleApplicationService;
import com.zirocraft.zirologistics.wms.security.authentication.http.WmsAuthenticationExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlatformWmsExceptionAdvicePrecedenceTest {

    @Test
    void platformControllerUsesPlatformEnvelopeBeforeBroadWmsFallback() throws Exception {
        PlatformControlPlaneReadService reads = mock(PlatformControlPlaneReadService.class);
        when(reads.listOperators(any(), any(), any()))
                .thenThrow(new IllegalStateException("jdbc:mysql://internal/private"));

        PlatformControlPlaneController controller = new PlatformControlPlaneController(
                reads,
                mock(PlatformOperatorRoleAdministrationService.class),
                mock(PlatformTenantLifecycleApplicationService.class),
                mock(PlatformSupportGrantService.class),
                mock(PlatformSupportTenantMetadataReadService.class));

        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(
                        new WmsAuthenticationExceptionHandler(),
                        new PlatformControlPlaneExceptionHandler())
                .build();

        mvc.perform(get("/api/platform/v1/operators"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("The request could not be completed."))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }
}
