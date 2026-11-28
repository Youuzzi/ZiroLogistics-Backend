package com.zirocraft.zirologistics.wms.platform.support.application;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;

/**
 * The deliberately narrow first consumer of approved support grants.
 * Only tenant platform metadata is exposed; operational, identity and inventory
 * records are outside this service's contract.
 */
@Service
@Profile("wms")
public class PlatformSupportTenantMetadataReadService {
    private final PlatformSupportGrantAccessEvaluator accessEvaluator;
    private final JdbcTemplate jdbc;

    public PlatformSupportTenantMetadataReadService(
            PlatformSupportGrantAccessEvaluator accessEvaluator,
            JdbcTemplate jdbc) {
        this.accessEvaluator = Objects.requireNonNull(accessEvaluator);
        this.jdbc = Objects.requireNonNull(jdbc);
    }

    /**
     * Authorization, access audit and metadata read share one transaction.
     * The evaluator's MANDATORY boundary locks the approved grant, tenant and
     * operator until this scoped query completes.
     */
    @Transactional
    public TenantMetadata read(
            String tenantPublicId,
            String grantPublicId,
            String operationRef) {
        PlatformSupportGrantAccessEvaluator.AuthorizedSupportRead authorization =
                accessEvaluator.authorizeRead(
                        tenantPublicId,
                        grantPublicId,
                        PlatformSupportScope.TENANT_METADATA_READ,
                        operationRef);

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT public_id, tenant_code, legal_name, display_name,
                       status, timezone, default_currency
                  FROM tenants
                 WHERE id = ? AND public_id = ?
                """, authorization.tenantDatabaseId(), tenantPublicId);

        return new TenantMetadata(
                (String) row.get("public_id"),
                (String) row.get("tenant_code"),
                (String) row.get("legal_name"),
                (String) row.get("display_name"),
                (String) row.get("status"),
                (String) row.get("timezone"),
                (String) row.get("default_currency"));
    }

    public record TenantMetadata(
            String tenantPublicId,
            String tenantCode,
            String legalName,
            String displayName,
            String status,
            String timezone,
            String defaultCurrency) {
        public TenantMetadata {
            Objects.requireNonNull(tenantPublicId);
            Objects.requireNonNull(tenantCode);
            Objects.requireNonNull(legalName);
            Objects.requireNonNull(displayName);
            Objects.requireNonNull(status);
            Objects.requireNonNull(timezone);
            Objects.requireNonNull(defaultCurrency);
        }
    }
}
