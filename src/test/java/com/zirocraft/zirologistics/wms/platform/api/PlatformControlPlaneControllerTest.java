package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformOperatorRoleAdministrationService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantRequest;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportTenantMetadataReadService;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleApplicationService;
import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleAction;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PlatformControlPlaneControllerTest {

    @Test
    void roleAssignmentDelegatesPathIdentityAndRequestDataWithoutActorInput() {
        var roles = mock(PlatformOperatorRoleAdministrationService.class);
        var controller = controller(roles, mock(PlatformTenantLifecycleApplicationService.class),
                mock(PlatformSupportGrantService.class), mock(PlatformSupportTenantMetadataReadService.class));
        LocalDateTime expiry = LocalDateTime.parse("2026-12-01T12:00:00");

        var response = controller.assignOperatorRole("a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10",
                new PlatformControlPlaneController.RoleAssignmentRequest(
                        "PLATFORM_SUPPORT_OPERATOR", "Approved operational coverage", 
                        "e2e2c9c5-c4d5-4e5b-a8e4-6e9e5b6a4c10", expiry));

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(roles).assignRole("a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10",
                "PLATFORM_SUPPORT_OPERATOR", "Approved operational coverage",
                "e2e2c9c5-c4d5-4e5b-a8e4-6e9e5b6a4c10", expiry);
    }

    @Test
    void lifecycleTenantIdentityComesFromPathAndNotFromCallerBody() {
        var lifecycle = mock(PlatformTenantLifecycleApplicationService.class);
        var controller = controller(mock(PlatformOperatorRoleAdministrationService.class), lifecycle,
                mock(PlatformSupportGrantService.class), mock(PlatformSupportTenantMetadataReadService.class));
        String tenantId = "a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10";

        var response = controller.transitionTenant(tenantId,
                new PlatformControlPlaneController.TenantLifecycleCommand(
                        WmsTenantLifecycleAction.SUSPEND, "Confirmed security incident", 
                        "e2e2c9c5-c4d5-4e5b-a8e4-6e9e5b6a4c10", "SUSPEND"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var captor = org.mockito.ArgumentCaptor.forClass(
                com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleRequest.class);
        verify(lifecycle).transition(captor.capture());
        assertEquals(tenantId, captor.getValue().tenantPublicId());
    }

    @Test
    void supportGrantCreationDelegatesRequestAndReturnsCreatedIdentifier() {
        var grants = mock(PlatformSupportGrantService.class);
        when(grants.requestGrant(any(PlatformSupportGrantRequest.class))).thenReturn(
                "b5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10");
        var controller = controller(mock(PlatformOperatorRoleAdministrationService.class),
                mock(PlatformTenantLifecycleApplicationService.class), grants,
                mock(PlatformSupportTenantMetadataReadService.class));
        var request = new PlatformSupportGrantRequest(
                "a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10", "Incident metadata review",
                "e2e2c9c5-c4d5-4e5b-a8e4-6e9e5b6a4c10",
                java.time.Instant.parse("2026-11-29T12:00:00Z"),
                java.time.Instant.parse("2026-11-29T13:00:00Z"),
                Set.of(com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportScope.TENANT_METADATA_READ));

        var response = controller.requestSupportGrant(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("b5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10", response.getBody().grantPublicId());
        verify(grants).requestGrant(request);
    }

    @Test
    void operatorAndTenantInventoryRoutesDelegateToPermissionGatedReadService() {
        var reads = mock(PlatformControlPlaneReadService.class);
        var controller = new PlatformControlPlaneController(reads,
                mock(PlatformOperatorRoleAdministrationService.class),
                mock(PlatformTenantLifecycleApplicationService.class),
                mock(PlatformSupportGrantService.class),
                mock(PlatformSupportTenantMetadataReadService.class));
        when(reads.listOperators(0, 25, "ACTIVE")).thenReturn(java.util.Map.of("items", java.util.List.of()));
        when(reads.listTenants(1, 10, null)).thenReturn(java.util.Map.of("items", java.util.List.of()));

        assertEquals(HttpStatus.OK, controller.listOperators(0, 25, "ACTIVE").getStatusCode());
        assertEquals(HttpStatus.OK, controller.listTenants(1, 10, null).getStatusCode());
        controller.getOperator("a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10");
        controller.getTenant("b5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10");

        verify(reads).listOperators(0, 25, "ACTIVE");
        verify(reads).listTenants(1, 10, null);
        verify(reads).getOperator("a5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10");
        verify(reads).getTenant("b5f2b7b5-8e7c-4d0b-9f8a-1e6a0d2b8a10");
    }

    private static PlatformControlPlaneController controller(
            PlatformOperatorRoleAdministrationService roles,
            PlatformTenantLifecycleApplicationService lifecycle,
            PlatformSupportGrantService grants,
            PlatformSupportTenantMetadataReadService metadata) {
        return new PlatformControlPlaneController(
                mock(PlatformControlPlaneReadService.class), roles, lifecycle, grants, metadata);
    }
}
