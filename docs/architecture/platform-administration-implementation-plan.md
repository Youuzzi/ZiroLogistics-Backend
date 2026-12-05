# Platform Administration Implementation Plan

**Status:** Partially implemented WMS-local foundation and management API. End-to-end platform MFA/login HTTP, first-operator provisioning, complete six-role permission matrix, Central Identity, Central Platform and product adapters remain open. See [Central Platform integration architecture](zirocraft-central-platform-integration-architecture.md) and the [current CAP-009 audit](../audits/wms-platform-administration-cap009-audit-2026-12-01.md).
**Source checkpoint reviewed for this plan refresh:** WMS mainline `02f3f73523d960c1cf781d82b9873140d627241c` (2026-12-05). PR #531's V37 opt-in platform MySQL login-throttle adapter remains a persistence foundation; PR #544 adds only Argon2 test/CI hardening. Credential login is still not exposed through a platform HTTP adapter, and end-to-end MFA/bootstrap remain incomplete.
**Primary architecture:** `docs/architecture/platform-administration-and-operations.md`.

## 1. Current implementation boundary

V29 establishes platform operators, roles, permissions, assignments, MFA/recovery persistence, and authentication events. V30 establishes support-grant governance; V37 adds isolated platform login-throttle bucket persistence and its opt-in MySQL adapter. Service-layer primitives include platform credential authentication, platform JWT issuance/conversion, persisted permission evaluation, role assignment, tenant lifecycle authorization, and support-grant administration. The bounded `PlatformControlPlaneController` now exposes operator/tenant reads, role assignment/revocation, tenant lifecycle transitions and support-grant request/decision/revocation plus metadata-only support access. These slices still do not form a complete platform administration lifecycle or first-operator onboarding workflow.


The repository has tenant-scoped authentication and authorization plus partial platform control-plane foundations. The bounded platform management HTTP surface is implemented, but the platform bootstrap still creates a tenant owner, not a platform operator; no controlled first Platform Owner provisioning operation is established.

Tenant lifecycle/provisioning code can record `actor_type = PLATFORM_OPERATOR` and an `operator_reference` string. That string is audit attribution only: the current lifecycle service validates its syntax but does not resolve it to an authenticated, persisted operator identity. It must not be exposed as an authenticated administrative API.

## 2. Control-plane/data-plane invariants

1. Platform and tenant identities are distinct principals, even if one human is separately enrolled in both systems.
2. Platform and tenant JWT audiences, token purposes, authentication chains, and route namespaces are distinct.
3. Platform permissions never enter the tenant permission catalogue; tenant roles never grant platform authority.
4. Tenant lifecycle operations require an authenticated platform principal and operation-specific permission.
5. Platform tenant metadata access does not grant access to warehouse transactions.
6. Support access is explicit, time-limited, reason-bound, revocable, and audited; no standing impersonation or platform god-mode.
7. Every command/background execution records a verifiable service/operator identity, not a caller-supplied label.

## 3. Implementation slices

### Slice 1 — Platform identity persistence
**Implemented foundation — V29.**
V29 adds platform operators, platform roles, platform permissions, operator-role assignments, role-permission grants, MFA/recovery persistence, and platform authentication events. A controlled first-operator provisioning operation remains open. Use opaque public IDs, normalized unique email, adaptive password hashes, lifecycle status, credential version, and UTC audit timestamps.

### Slice 2 — Platform authentication
**Partially implemented.** `PlatformCredentialAuthenticationService`, `PlatformJwtTokenService`, `PlatformJwtAuthenticationConverter`, and a separate platform JWT/security configuration exist. The credential use case is not composed into an HTTP adapter. V37 now provides a concrete platform-specific MySQL throttle adapter behind opt-in configuration; deployed policy and secret activation remain unverified. The token issuer requires a recent successful MFA timestamp, but TOTP enrollment/verification, recovery, challenge orchestration, and login controllers remain open. Keep existing tenant token claims and tenant auth flow unchanged.

### Slice 3 — Platform authorization boundary
**Partially implemented.** A dedicated `/api/platform/v1/**` security chain, separate decoder, token-purpose validation, cross-trust-domain rejection primitives and fail-closed `PlatformPermissionEvaluator` exist. `PlatformControlPlaneController` now exposes a bounded management surface; see the versioned HTTP contract for current routes and test gates. This remains WMS-local and is not a Central Platform adapter.

### Slice 4 — Tenant lifecycle integration
**Service and HTTP route implemented in WMS; Central Platform adapter not implemented.** `PlatformTenantLifecycleApplicationService` derives the actor from Spring Security and applies action-specific permissions; `PlatformControlPlaneController` exposes the lifecycle route. The separate command-mode lifecycle runner still uses a validated operator reference as audit attribution, not authenticated identity.

### Slice 5 — Support access and break-glass
**Governance and one narrow consumer implemented.** V30 and `PlatformSupportGrantService` implement request, approval/rejection, revocation, audit, a four-hour maximum, and a fixed read-only scope allowlist. `PlatformSupportTenantMetadataReadService` consumes only `TENANT_METADATA_READ`; no warehouse transaction or impersonation access is granted.

### Slice 6 — Platform role and permission governance
**Persistence and role-administration foundation implemented.** V29 seeds the six platform role definitions and permission catalogue; `PlatformOperatorRoleAdministrationService` enforces actor permission, delegation ceilings, no self-assignment, no routine `PLATFORM_OWNER` assignment, expiry, and audit. A complete platform HTTP administration surface and final role-to-permission product policy remain open. Billing role presence is not evidence that billing capabilities are implemented.

## 4. Seeded platform role catalogue

V29 seeds the following role codes, separate from tenant system-role templates. Their presence does not mean an initial operator has been provisioned or assigned them:
- `PLATFORM_OWNER`
- `PLATFORM_ADMIN`
- `PLATFORM_SUPPORT`
- `PLATFORM_BILLING_ADMIN`
- `PLATFORM_SECURITY_ADMIN`
- `PLATFORM_AUDITOR`

These are platform control-plane roles, not warehouse job titles. The permission catalogue carries risk levels, but the complete operational role-to-permission matrix and externally reachable administration workflow remain subject to implementation and verification. Billing permissions remain dormant until subscription and invoice workflows are implemented.

### Slice 6a — Reserved Platform Owner permission matrix
**V33 migration implemented.** The initial `PLATFORM_OWNER` permission matrix is seeded explicitly from the reviewed V29/V30 permission catalogue. The migration does not create an operator or an assignment. Other platform roles remain ungranted until their least-privilege matrices are approved. The first operator must receive this reserved role only through a one-time, audited bootstrap path; routine role administration must continue to reject `PLATFORM_OWNER` assignment. This matrix is a prerequisite, not proof that a first operator or a usable platform administration API exists.

## 5. Verification gates

- Migration clean-install and upgrade tests on MySQL 8.4.
- Platform operator lifecycle and credential-version invalidation tests.
- MFA-required authorization tests for privileged permissions.
- Cross-audience JWT rejection tests in both security planes.
- Platform route deny-by-default tests.
- Tenant lifecycle audit attribution tied to persisted operator ID.
- No change to legacy DB, frozen schema reference, existing tenant role grants, or tenant API v1 token semantics.


## 6. 2026-11-30 Central Platform alignment

This plan describes WMS as the first transitional implementation host, not the permanent owner of global operator identity. The six role codes exist in WMS V29, but a globally shared canonical catalogue is not deployed and complete mappings for all six roles are not established. WMS platform routes are not a substitute for the future product management adapter. Central Identity, Central Platform console and product adapter federation remain NOT IMPLEMENTED.
