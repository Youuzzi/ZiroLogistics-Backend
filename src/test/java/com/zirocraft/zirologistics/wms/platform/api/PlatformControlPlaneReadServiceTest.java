package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.authorization.application.PlatformPermissionEvaluator;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlatformControlPlaneReadServiceTest {
    private JdbcTemplate jdbc;
    private PlatformPermissionEvaluator permissions;
    private PlatformControlPlaneReadService service;
    private PlatformAuthenticatedPrincipal principal;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        permissions = mock(PlatformPermissionEvaluator.class);
        service = new PlatformControlPlaneReadService(jdbc, permissions);
        principal = new PlatformAuthenticatedPrincipal("platform-operator-public-id");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        when(permissions.hasPermission(eq(principal), anyString())).thenReturn(true);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void operatorListIsBoundedAndUsesPersistedOperatorReadPermission() {
        when(jdbc.queryForObject(contains("COUNT(*) FROM platform_operators"), eq(Long.class), isNull(), isNull()))
                .thenReturn(101L);
        when(jdbc.queryForList(contains("FROM platform_operators operator"), any(Object[].class)))
                .thenReturn(List.of(Map.of("publicId", "operator-1", "effectiveRoleCodes", "PLATFORM_AUDITOR")));

        Map<String, Object> page = service.listOperators(null, null, null);

        assertEquals(101L, page.get("totalElements"));
        assertEquals(25, page.get("size"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) page.get("items");
        assertEquals(List.of("PLATFORM_AUDITOR"), items.getFirst().get("effectiveRoles"));
        verify(permissions).hasPermission(principal, "PLATFORM_OPERATOR_READ");
        verify(jdbc).queryForList(contains("LIMIT ? OFFSET ?"), any(Object[].class));
    }

    @Test
    void tenantListRejectsUnsupportedStatusBeforeQueryingDatabase() {
        assertThrows(IllegalArgumentException.class, () -> service.listTenants(0, 25, "DELETED"));
        verifyNoInteractions(jdbc);
        verify(permissions).hasPermission(principal, "PLATFORM_TENANT_READ");
    }

    @Test
    void readDeniesWhenPersistedPermissionIsMissing() {
        when(permissions.hasPermission(principal, "PLATFORM_TENANT_READ")).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.listTenants(0, 25, null));
        verifyNoInteractions(jdbc);
    }

    @Test
    void readDeniesAtServiceBoundaryWhenPermissionStoreIsUnavailable() {
        PlatformPermissionEvaluator persistedPermissions = new PlatformPermissionEvaluator(jdbc);
        PlatformControlPlaneReadService failClosedService =
                new PlatformControlPlaneReadService(jdbc, persistedPermissions);
        when(jdbc.queryForObject(anyString(), eq(String.class),
                eq(principal.operatorPublicId()), eq("PLATFORM_TENANT_READ")))
                .thenThrow(new DataAccessResourceFailureException("authorization store unavailable"));

        assertThrows(AccessDeniedException.class,
                () -> failClosedService.listTenants(0, 25, null));
        verify(jdbc, never()).queryForList(anyString(), any(Object[].class));
    }

    @Test
    void detailRejectsNonCanonicalIdentifierBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class, () -> service.getOperator("not-a-uuid"));
        verify(permissions).hasPermission(principal, "PLATFORM_OPERATOR_READ");
        verifyNoInteractions(jdbc);
    }
}
