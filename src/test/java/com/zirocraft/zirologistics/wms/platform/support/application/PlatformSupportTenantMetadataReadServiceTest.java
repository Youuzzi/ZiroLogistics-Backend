package com.zirocraft.zirologistics.wms.platform.support.application;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlatformSupportTenantMetadataReadServiceTest {
    private final PlatformSupportGrantAccessEvaluator evaluator =
            mock(PlatformSupportGrantAccessEvaluator.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PlatformSupportTenantMetadataReadService service =
            new PlatformSupportTenantMetadataReadService(evaluator, jdbc);

    @AfterEach
    void clearMocks() {
        clearInvocations(evaluator, jdbc);
    }

    @Test
    void authorizesExactGrantBeforeReadingOnlyTenantMetadataByLockedDatabaseId() {
        String tenant = UUID.randomUUID().toString();
        String grant = UUID.randomUUID().toString();
        String operation = UUID.randomUUID().toString();
        when(evaluator.authorizeRead(tenant, grant,
                PlatformSupportScope.TENANT_METADATA_READ, operation))
                .thenReturn(new PlatformSupportGrantAccessEvaluator.AuthorizedSupportRead(
                        52L, 41L, grant, PlatformSupportScope.TENANT_METADATA_READ, operation));
        when(jdbc.queryForMap(anyString(), eq(52L), eq(tenant))).thenReturn(Map.of(
                "public_id", tenant,
                "tenant_code", "ACME-01",
                "legal_name", "Acme Logistics PT",
                "display_name", "Acme",
                "status", "ACTIVE",
                "timezone", "Asia/Jakarta",
                "default_currency", "IDR"));

        var metadata = service.read(tenant, grant, operation);

        assertThat(metadata.tenantPublicId()).isEqualTo(tenant);
        assertThat(metadata.tenantCode()).isEqualTo("ACME-01");
        assertThat(metadata.defaultCurrency()).isEqualTo("IDR");
        var order = inOrder(evaluator, jdbc);
        order.verify(evaluator).authorizeRead(tenant, grant,
                PlatformSupportScope.TENANT_METADATA_READ, operation);
        order.verify(jdbc).queryForMap(contains("FROM tenants"), eq(52L), eq(tenant));
        verifyNoMoreInteractions(evaluator, jdbc);
    }

    @Test
    void doesNotReadTenantDataWhenGrantAuthorizationFails() {
        String tenant = UUID.randomUUID().toString();
        String grant = UUID.randomUUID().toString();
        String operation = UUID.randomUUID().toString();
        when(evaluator.authorizeRead(tenant, grant,
                PlatformSupportScope.TENANT_METADATA_READ, operation))
                .thenThrow(new PlatformSupportGrantRejectedException());

        assertThatThrownBy(() -> service.read(tenant, grant, operation))
                .isInstanceOf(PlatformSupportGrantRejectedException.class);

        verifyNoInteractions(jdbc);
    }

    @Test
    void readMethodRequiresOneTransactionForAuthorizationAuditAndScopedQuery() throws Exception {
        var method = PlatformSupportTenantMetadataReadService.class.getMethod(
                "read", String.class, String.class, String.class);
        assertThat(method.getAnnotation(Transactional.class)).isNotNull();
    }
}
