package com.zirocraft.zirologistics.wms.platform.support.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zirocraft.zirologistics.wms.platform.authorization.application.PlatformPermissionEvaluator;
import com.zirocraft.zirologistics.wms.platform.security.PlatformAuthenticatedPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Enforces an approved support grant at the point tenant data is read.
 *
 * The caller must invoke this from the same transaction as the scoped read.
 * The grant, tenant and operator rows are locked until that transaction ends,
 * so a concurrent revocation cannot race past the authorization decision.
 */
@Service
@Profile("wms")
public class PlatformSupportGrantAccessEvaluator {
    private static final Duration MAX_MFA_AGE = Duration.ofMinutes(5);
    private static final String ACCESS_SQL = """
            SELECT support_grant.id AS grant_id,
                   support_grant.tenant_id AS tenant_id,
                   operator.id AS actor_operator_id
              FROM platform_support_grants support_grant
              JOIN tenants tenant
                ON tenant.id = support_grant.tenant_id
              JOIN platform_operators operator
                ON operator.public_id = ?
              JOIN platform_support_grant_scopes grant_scope
                ON grant_scope.grant_id = support_grant.id
               AND grant_scope.scope_code = ?
             WHERE tenant.public_id = ?
               AND tenant.status = 'ACTIVE'
               AND operator.status = 'ACTIVE'
               AND operator.email_verified_at IS NOT NULL
               AND support_grant.requested_by_operator_id = operator.id
               AND support_grant.public_id = ?
               AND support_grant.status = 'APPROVED'
               AND support_grant.revoked_at IS NULL
               AND support_grant.starts_at <= UTC_TIMESTAMP(6)
               AND support_grant.expires_at > UTC_TIMESTAMP(6)
             FOR UPDATE
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final PlatformPermissionEvaluator permissions;
    private final Clock clock;

    @Autowired
    public PlatformSupportGrantAccessEvaluator(
            JdbcTemplate jdbc, ObjectMapper objectMapper, PlatformPermissionEvaluator permissions) {
        this(jdbc, objectMapper, permissions, Clock.systemUTC());
    }

    PlatformSupportGrantAccessEvaluator(
            JdbcTemplate jdbc, ObjectMapper objectMapper,
            PlatformPermissionEvaluator permissions, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.permissions = Objects.requireNonNull(permissions, "permissions must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * Requires a current grant for the authenticated platform operator,
     * exact tenant, exact read-only scope and time window. Access is audited
     * in the same transaction. Any missing row or persistence failure denies.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuthorizedSupportRead authorizeRead(
            String tenantPublicId,
            String grantPublicId,
            PlatformSupportScope scope,
            String operationRef) {
        PlatformAuthenticatedPrincipal actor = authenticatedActor();
        // A grant is not a substitute for the operator's current persisted platform permission.
        // Resolve it on every read so role/permission revocation takes effect immediately.
        if (scope != PlatformSupportScope.TENANT_METADATA_READ
                || !permissions.hasPermission(actor, "PLATFORM_TENANT_METADATA_READ")) {
            throw new PlatformSupportGrantRejectedException();
        }

        Instant mfaAt = actor.mfaAuthenticatedAt();
        Instant now = clock.instant();
        if (mfaAt == null || mfaAt.isAfter(now) || mfaAt.isBefore(now.minus(MAX_MFA_AGE))) {
            throw new PlatformSupportGrantRejectedException();
        }

        String tenantId = canonicalUuid(tenantPublicId);
        String grantId = canonicalUuid(grantPublicId);
        String operation = canonicalUuid(operationRef);
        if (scope == null) throw new PlatformSupportGrantRejectedException();

        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    ACCESS_SQL, actor.operatorPublicId(), scope.name(), tenantId, grantId);
            if (rows.size() != 1) throw new PlatformSupportGrantRejectedException();

            Map<String, Object> row = rows.getFirst();
            long grantDatabaseId = requiredLong(row, "grant_id");
            long tenantDatabaseId = requiredLong(row, "tenant_id");
            long actorDatabaseId = requiredLong(row, "actor_operator_id");

            int audited = jdbc.update("""
                    INSERT INTO platform_audit_events
                      (public_id, actor_operator_id, operation_ref, event_type,
                       subject_type, subject_public_id, reason, change_payload)
                    VALUES (?, ?, ?, 'SUPPORT_GRANT_ACCESS', 'SUPPORT_GRANT', ?,
                            'Approved scoped support read', ?)
                    """,
                    UUID.randomUUID().toString(), actorDatabaseId, operation, grantId,
                    objectMapper.writeValueAsString(Map.of(
                            "tenantPublicId", tenantId,
                            "scope", scope.name(),
                            "grantDatabaseId", grantDatabaseId)));
            if (audited != 1) throw new PlatformSupportGrantRejectedException();

            return new AuthorizedSupportRead(tenantDatabaseId, grantDatabaseId, grantId, scope, operation);
        } catch (DataAccessException | JsonProcessingException failure) {
            throw new PlatformSupportGrantRejectedException();
        }
    }

    private static PlatformAuthenticatedPrincipal authenticatedActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof PlatformAuthenticatedPrincipal principal)) {
            throw new PlatformSupportGrantRejectedException();
        }
        return principal;
    }

    private static long requiredLong(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (!(value instanceof Number number)) throw new PlatformSupportGrantRejectedException();
        return number.longValue();
    }

    private static String canonicalUuid(String value) {
        try {
            UUID parsed = UUID.fromString(value);
            if (!parsed.toString().equals(value.toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException();
            }
            return parsed.toString();
        } catch (RuntimeException invalid) {
            throw new PlatformSupportGrantRejectedException();
        }
    }

    public record AuthorizedSupportRead(
            long tenantDatabaseId,
            long grantDatabaseId,
            String grantPublicId,
            PlatformSupportScope scope,
            String operationRef) {
        public AuthorizedSupportRead {
            if (tenantDatabaseId < 1 || grantDatabaseId < 1
                    || grantPublicId == null || operationRef == null || scope == null) {
                throw new IllegalArgumentException("Authorized support read context is invalid");
            }
        }
    }
}
