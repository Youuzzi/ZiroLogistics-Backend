package com.zirocraft.zirologistics.wms.platform.support.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zirocraft.zirologistics.wms.platform.authorization.application.PlatformPermissionEvaluator;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.mockito.InOrder;

class PlatformSupportGrantAccessEvaluatorTest {
    private JdbcTemplate jdbc;
    private PlatformPermissionEvaluator permissions;
    private PlatformSupportGrantAccessEvaluator evaluator;
    private static final Instant NOW = Instant.parse("2026-11-28T17:00:00Z");
    private final String actor = UUID.randomUUID().toString();
    private final String tenant = UUID.randomUUID().toString();
    private final String grant = UUID.randomUUID().toString();
    private final String operation = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        permissions = mock(PlatformPermissionEvaluator.class);
        when(permissions.hasPermission(any(), eq("PLATFORM_TENANT_METADATA_READ"))).thenReturn(true);
        evaluator = new PlatformSupportGrantAccessEvaluator(
                jdbc, new ObjectMapper(), permissions, Clock.fixed(NOW, ZoneOffset.UTC));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new PlatformAuthenticatedPrincipal(actor, NOW.minusSeconds(60)), null, List.of()));
        SecurityContextHolder.setContext(context);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authorizesExactActiveOperatorTenantGrantScopeAndWritesAudit() {
        when(jdbc.queryForList(contains("FROM platform_support_grants"), eq((Object) actor),
                eq((Object) "TENANT_METADATA_READ"), eq((Object) tenant), eq((Object) grant)))
                .thenReturn(List.of(Map.of(
                        "grant_id", 41L, "tenant_id", 52L, "actor_operator_id", 63L)));
        when(jdbc.update(contains("SUPPORT_GRANT_ACCESS"), any(), eq(63L), eq(operation),
                eq(grant), anyString())).thenReturn(1);

        var authorized = evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation);

        assertThat(authorized.tenantDatabaseId()).isEqualTo(52L);
        assertThat(authorized.grantDatabaseId()).isEqualTo(41L);
        assertThat(authorized.grantPublicId()).isEqualTo(grant);
        assertThat(authorized.scope()).isEqualTo(PlatformSupportScope.TENANT_METADATA_READ);
        // The row-locking authorization read must complete before the access audit is written.
        // This serializes a concurrent revoke against the protected read transaction.
        InOrder lockBeforeAudit = inOrder(jdbc);
        lockBeforeAudit.verify(jdbc).queryForList(contains("FOR UPDATE"), eq((Object) actor),
                eq((Object) "TENANT_METADATA_READ"), eq((Object) tenant), eq((Object) grant));
        lockBeforeAudit.verify(jdbc).update(contains("SUPPORT_GRANT_ACCESS"), any(), eq(63L), eq(operation),
                eq(grant), contains("TENANT_METADATA_READ"));
    }


    @Test
    void deniesWhenCurrentPlatformMetadataPermissionHasBeenRevoked() {
        when(permissions.hasPermission(any(), eq("PLATFORM_TENANT_METADATA_READ"))).thenReturn(false);

        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);

        verify(permissions).hasPermission(any(), eq("PLATFORM_TENANT_METADATA_READ"));
        verifyNoInteractions(jdbc);
    }

    @Test
    void deniesWhenNoExactApprovedGrantMatchesAndDoesNotAudit() {
        when(jdbc.queryForList(contains("FROM platform_support_grants"), any(), any(), any(), any()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);

        verify(jdbc, never()).update(contains("SUPPORT_GRANT_ACCESS"), any(), any(), any(), any(), any());
    }

    @Test
    void failsClosedWhenGrantOrOperatorLookupFails() {
        when(jdbc.queryForList(contains("FROM platform_support_grants"), any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);

        verify(jdbc, never()).update(contains("SUPPORT_GRANT_ACCESS"), any(), any(), any(), any(), any());
    }

    @Test
    void deniesWhenAccessAuditCannotBePersisted() {
        when(jdbc.queryForList(contains("FROM platform_support_grants"), any(), any(), any(), any()))
                .thenReturn(List.of(Map.of(
                        "grant_id", 41L, "tenant_id", 52L, "actor_operator_id", 63L)));
        when(jdbc.update(contains("SUPPORT_GRANT_ACCESS"), any(), any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);
    }

    @Test
    void rejectsMissingPlatformAuthenticationAndMalformedIdentifiers() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new PlatformAuthenticatedPrincipal(actor, NOW.minusSeconds(60)), null, List.of()));
        assertThatThrownBy(() -> evaluator.authorizeRead(
                "not-a-tenant", grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);
    }

    @Test
    void deniesSupportReadWhenPlatformMfaIsMissingOrStale() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new PlatformAuthenticatedPrincipal(actor), null, List.of()));

        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);
        verifyNoInteractions(jdbc);

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new PlatformAuthenticatedPrincipal(actor, NOW.minusSeconds(301)), null, List.of()));
        assertThatThrownBy(() -> evaluator.authorizeRead(
                tenant, grant, PlatformSupportScope.TENANT_METADATA_READ, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);
        verifyNoInteractions(jdbc);
    }
}
