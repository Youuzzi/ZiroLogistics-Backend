package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.authorization.application.PlatformPermissionEvaluator;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Safe, bounded read projections for the platform control plane.
 * Sensitive credential, MFA, recovery, token and raw email columns are never selected.
 */
@Service
@Profile("wms")
public class PlatformControlPlaneReadService {
    private static final int DEFAULT_SIZE = 25;
    private static final int MAX_SIZE = 100;
    private static final int MAX_PAGE = 1_000_000;

    private static final String OPERATOR_FILTER = " WHERE (? IS NULL OR operator.status = ?) ";
    private static final String TENANT_FILTER = " WHERE (? IS NULL OR tenant.status = ?) ";

    private final JdbcTemplate jdbc;
    private final PlatformPermissionEvaluator permissions;

    public PlatformControlPlaneReadService(JdbcTemplate jdbc, PlatformPermissionEvaluator permissions) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.permissions = Objects.requireNonNull(permissions);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listOperators(Integer requestedPage, Integer requestedSize, String status) {
        requirePermission("PLATFORM_OPERATOR_READ");
        int page = page(requestedPage);
        int size = size(requestedSize);
        String filter = operatorStatus(status);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM platform_operators operator" + OPERATOR_FILTER,
                Long.class, filter, filter);
        List<Map<String, Object>> items = jdbc.queryForList("""
                SELECT operator.public_id AS publicId,
                       operator.status AS status,
                       CASE WHEN operator.email_verified_at IS NULL THEN FALSE ELSE TRUE END AS emailVerified,
                       CONCAT(LEFT(SUBSTRING_INDEX(operator.email, '@', 1), 1), '***@',
                              SUBSTRING_INDEX(operator.email, '@', -1)) AS maskedEmail,
                       operator.created_at AS createdAt,
                       operator.updated_at AS updatedAt,
                       COALESCE(GROUP_CONCAT(DISTINCT role.role_code ORDER BY role.role_code SEPARATOR ','), '') AS effectiveRoleCodes
                  FROM platform_operators operator
                  LEFT JOIN platform_operator_roles assignment
                    ON assignment.operator_id = operator.id
                   AND assignment.revoked_at IS NULL
                   AND (assignment.expires_at IS NULL OR assignment.expires_at > UTC_TIMESTAMP(6))
                  LEFT JOIN platform_roles role
                    ON role.id = assignment.role_id AND role.status = 'ACTIVE'
                """ + OPERATOR_FILTER + """
                 GROUP BY operator.id, operator.public_id, operator.status,
                          operator.email_verified_at, operator.email, operator.created_at, operator.updated_at
                 ORDER BY operator.created_at DESC, operator.id DESC
                 LIMIT ? OFFSET ?
                """, filter, filter, size, offset(page, size));
        List<Map<String, Object>> safeItems = items.stream().map(PlatformControlPlaneReadService::safeOperator).toList();
        return pageResult(safeItems, page, size, total);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOperator(String operatorPublicId) {
        requirePermission("PLATFORM_OPERATOR_READ");
        String id = canonicalUuid(operatorPublicId, "operator public ID");
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT operator.public_id AS publicId,
                       operator.status AS status,
                       CASE WHEN operator.email_verified_at IS NULL THEN FALSE ELSE TRUE END AS emailVerified,
                       CONCAT(LEFT(SUBSTRING_INDEX(operator.email, '@', 1), 1), '***@',
                              SUBSTRING_INDEX(operator.email, '@', -1)) AS maskedEmail,
                       operator.created_at AS createdAt,
                       operator.updated_at AS updatedAt,
                       COALESCE(GROUP_CONCAT(DISTINCT role.role_code ORDER BY role.role_code SEPARATOR ','), '') AS effectiveRoleCodes
                  FROM platform_operators operator
                  LEFT JOIN platform_operator_roles assignment
                    ON assignment.operator_id = operator.id
                   AND assignment.revoked_at IS NULL
                   AND (assignment.expires_at IS NULL OR assignment.expires_at > UTC_TIMESTAMP(6))
                  LEFT JOIN platform_roles role
                    ON role.id = assignment.role_id AND role.status = 'ACTIVE'
                 WHERE operator.public_id = ?
                 GROUP BY operator.id, operator.public_id, operator.status,
                          operator.email_verified_at, operator.email, operator.created_at, operator.updated_at
                """, id);
        if (rows.isEmpty()) throw new PlatformControlPlaneResourceNotFoundException();
        return safeOperator(rows.getFirst());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listTenants(Integer requestedPage, Integer requestedSize, String status) {
        requirePermission("PLATFORM_TENANT_READ");
        int page = page(requestedPage);
        int size = size(requestedSize);
        String filter = tenantStatus(status);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tenants tenant" + TENANT_FILTER, Long.class, filter, filter);
        List<Map<String, Object>> items = jdbc.queryForList("""
                SELECT tenant.public_id AS publicId,
                       tenant.tenant_code AS tenantCode,
                       tenant.legal_name AS legalName,
                       tenant.display_name AS displayName,
                       tenant.status AS status,
                       tenant.timezone AS timezone,
                       tenant.default_currency AS defaultCurrency,
                       tenant.created_at AS createdAt,
                       tenant.updated_at AS updatedAt,
                       tenant.version AS version
                  FROM tenants tenant
                """ + TENANT_FILTER + """
                 ORDER BY tenant.created_at DESC, tenant.id DESC
                 LIMIT ? OFFSET ?
                """, filter, filter, size, offset(page, size));
        return pageResult(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTenant(String tenantPublicId) {
        requirePermission("PLATFORM_TENANT_READ");
        String id = canonicalUuid(tenantPublicId, "tenant public ID");
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT tenant.public_id AS publicId,
                       tenant.tenant_code AS tenantCode,
                       tenant.legal_name AS legalName,
                       tenant.display_name AS displayName,
                       tenant.status AS status,
                       tenant.timezone AS timezone,
                       tenant.default_currency AS defaultCurrency,
                       tenant.created_at AS createdAt,
                       tenant.updated_at AS updatedAt,
                       tenant.version AS version
                  FROM tenants tenant
                 WHERE tenant.public_id = ?
                """, id);
        if (rows.isEmpty()) throw new PlatformControlPlaneResourceNotFoundException();
        return new LinkedHashMap<>(rows.getFirst());
    }

    private void requirePermission(String permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof PlatformAuthenticatedPrincipal principal)
                || !permissions.hasPermission(principal, permission)) {
            throw new org.springframework.security.access.AccessDeniedException("Platform read denied");
        }
    }

    private static Map<String, Object> safeOperator(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>(row);
        Object roleCodes = result.remove("effectiveRoleCodes");
        result.put("effectiveRoles", roleCodes == null || roleCodes.toString().isBlank()
                ? List.of() : List.of(roleCodes.toString().split(",")));
        return result;
    }

    private static Map<String, Object> pageResult(
            List<Map<String, Object>> items, int page, int size, Long totalValue) {
        long total = totalValue == null ? 0L : totalValue;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", total);
        result.put("totalPages", total == 0 ? 0 : (total + size - 1) / size);
        return result;
    }

    private static int page(Integer value) {
        int result = value == null ? 0 : value;
        if (result < 0 || result > MAX_PAGE) throw new IllegalArgumentException("Page is out of range");
        return result;
    }

    private static int size(Integer value) {
        int result = value == null ? DEFAULT_SIZE : value;
        if (result < 1 || result > MAX_SIZE) throw new IllegalArgumentException("Page size is out of range");
        return result;
    }

    private static long offset(int page, int size) {
        return Math.multiplyExact((long) page, size);
    }

    private static String operatorStatus(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("INVITED", "ACTIVE", "SUSPENDED", "DISABLED").contains(normalized)) {
            throw new IllegalArgumentException("Operator status is invalid");
        }
        return normalized;
    }

    private static String tenantStatus(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("ACTIVE", "SUSPENDED", "CLOSED").contains(normalized)) {
            throw new IllegalArgumentException("Tenant status is invalid");
        }
        return normalized;
    }

    private static String canonicalUuid(String value, String field) {
        try {
            UUID parsed = UUID.fromString(value);
            if (!parsed.toString().equals(value.toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException();
            }
            return parsed.toString();
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Platform " + field + " is invalid");
        }
    }
}
