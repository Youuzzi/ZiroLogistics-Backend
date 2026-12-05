package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformOperatorRoleAdministrationService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantRequest;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantService;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportTenantMetadataReadService;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleApplicationService;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleRequest;
import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleAction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Versioned Platform control-plane HTTP adapters.
 *
 * Actor identity is intentionally absent from every request DTO; application
 * services derive it from PlatformAuthenticatedPrincipal in the SecurityContext
 * and re-evaluate persisted permissions at the point of use.
 */
@RestController
@Profile("wms")
@RequestMapping("/api/platform/v1")
public class PlatformControlPlaneController {
    private final PlatformControlPlaneReadService reads;
    private final PlatformOperatorRoleAdministrationService roleAdministration;
    private final PlatformTenantLifecycleApplicationService tenantLifecycle;
    private final PlatformSupportGrantService supportGrants;
    private final PlatformSupportTenantMetadataReadService supportMetadata;

    public PlatformControlPlaneController(
            PlatformControlPlaneReadService reads,
            PlatformOperatorRoleAdministrationService roleAdministration,
            PlatformTenantLifecycleApplicationService tenantLifecycle,
            PlatformSupportGrantService supportGrants,
            PlatformSupportTenantMetadataReadService supportMetadata) {
        this.reads = Objects.requireNonNull(reads);
        this.roleAdministration = Objects.requireNonNull(roleAdministration);
        this.tenantLifecycle = Objects.requireNonNull(tenantLifecycle);
        this.supportGrants = Objects.requireNonNull(supportGrants);
        this.supportMetadata = Objects.requireNonNull(supportMetadata);
    }

    @GetMapping("/operators")
    public ResponseEntity<Object> listOperators(
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "25") Integer size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(reads.listOperators(page, size, status));
    }

    @GetMapping("/operators/{operatorPublicId}")
    public ResponseEntity<Object> getOperator(@PathVariable String operatorPublicId) {
        return ResponseEntity.ok(reads.getOperator(operatorPublicId));
    }

    @GetMapping("/tenants")
    public ResponseEntity<Object> listTenants(
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "25") Integer size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(reads.listTenants(page, size, status));
    }

    @GetMapping("/tenants/{tenantPublicId}")
    public ResponseEntity<Object> getTenant(@PathVariable String tenantPublicId) {
        return ResponseEntity.ok(reads.getTenant(tenantPublicId));
    }

    @PostMapping("/operators/{operatorPublicId}/roles")
    public ResponseEntity<Void> assignOperatorRole(
            @PathVariable String operatorPublicId, @Valid @RequestBody RoleAssignmentRequest request) {
        Objects.requireNonNull(request, "role assignment request is required");
        roleAdministration.assignRole(operatorPublicId, request.roleCode(), request.reason(),
                request.operationRef(), request.expiresAtUtc());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/operators/{operatorPublicId}/roles/{roleCode}")
    public ResponseEntity<Void> revokeOperatorRole(
            @PathVariable String operatorPublicId, @PathVariable String roleCode,
            @Valid @RequestBody RoleRevocationRequest request) {
        Objects.requireNonNull(request, "role revocation request is required");
        roleAdministration.revokeRole(operatorPublicId, roleCode, request.reason(), request.operationRef());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/tenants/{tenantPublicId}/lifecycle-transitions")
    public ResponseEntity<Object> transitionTenant(
            @PathVariable String tenantPublicId, @Valid @RequestBody TenantLifecycleCommand request) {
        Objects.requireNonNull(request, "tenant lifecycle request is required");
        var result = tenantLifecycle.transition(new PlatformTenantLifecycleRequest(
                request.action(), tenantPublicId, request.reason(), request.operationRef(), request.confirmation()));
        return ResponseEntity.ok(result);
    }

    @PostMapping("/support-grants")
    public ResponseEntity<SupportGrantCreated> requestSupportGrant(
            @Valid @RequestBody PlatformSupportGrantRequest request) {
        String grantPublicId = supportGrants.requestGrant(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(new SupportGrantCreated(grantPublicId));
    }

    @PostMapping("/support-grants/{grantPublicId}/approve")
    public ResponseEntity<Void> approveSupportGrant(
            @PathVariable String grantPublicId, @Valid @Valid @RequestBody GrantDecisionRequest request) {
        Objects.requireNonNull(request, "support grant decision is required");
        supportGrants.approveGrant(grantPublicId, request.reason(), request.operationRef());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/support-grants/{grantPublicId}/reject")
    public ResponseEntity<Void> rejectSupportGrant(
            @PathVariable String grantPublicId, @Valid @RequestBody GrantDecisionRequest request) {
        Objects.requireNonNull(request, "support grant decision is required");
        supportGrants.rejectGrant(grantPublicId, request.reason(), request.operationRef());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/support-grants/{grantPublicId}/revoke")
    public ResponseEntity<Void> revokeSupportGrant(
            @PathVariable String grantPublicId, @Valid @RequestBody GrantDecisionRequest request) {
        Objects.requireNonNull(request, "support grant decision is required");
        supportGrants.revokeGrant(grantPublicId, request.reason(), request.operationRef());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tenants/{tenantPublicId}/support-grants/{grantPublicId}/metadata")
    public ResponseEntity<PlatformSupportTenantMetadataReadService.TenantMetadata> readSupportTenantMetadata(
            @PathVariable String tenantPublicId, @PathVariable String grantPublicId,
            @RequestParam String operationRef) {
        return ResponseEntity.ok(supportMetadata.read(tenantPublicId, grantPublicId, operationRef));
    }

    public record RoleAssignmentRequest(
            @NotBlank @Pattern(regexp = "PLATFORM_[A-Z_]{2,76}") String roleCode,
            @NotBlank @Size(min = 10, max = 500) String reason,
            @NotBlank String operationRef,
            LocalDateTime expiresAtUtc) { }
    public record RoleRevocationRequest(
            @NotBlank @Size(min = 10, max = 500) String reason,
            @NotBlank String operationRef) { }
    public record TenantLifecycleCommand(
            @NotNull WmsTenantLifecycleAction action,
            @NotBlank @Size(min = 10, max = 500) String reason,
            @NotBlank String operationRef,
            String confirmation) { }
    public record GrantDecisionRequest(
            @NotBlank @Size(min = 10, max = 500) String reason,
            @NotBlank String operationRef) { }
    public record SupportGrantCreated(String grantPublicId) { }
}
