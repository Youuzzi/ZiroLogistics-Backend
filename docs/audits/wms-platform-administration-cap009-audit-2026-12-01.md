# CAP-009 — Platform Administration Source and Verification Audit

**Date:** 2026-12-01  
**Baseline:** WMS `main` after CAP-008 PR #490  
**Status:** IN PROGRESS — WMS-local control-plane inventory completed; authentication/MFA, bootstrap, authorization and HTTP verification gaps remain.  
**Scope:** WMS platform operator identity, authentication, authorization, role governance, tenant lifecycle, support grants, audit and control-plane API.

## Executive result

The repository contains a bounded WMS-local platform control plane, but not a complete SaaS Platform Administration capability. It is not ready for first-operator bootstrap or production enablement.

**Implemented foundations**
- V29 platform operator/role/permission persistence; V30 support-grant governance; V33 reserved `PLATFORM_OWNER` permission mapping; V34 first-owner bootstrap state; V35 TOTP replay watermark.
- Separate platform JWT decoder/configuration and ordered `/api/platform/v1/**` security chain, disabled by default.
- Persisted fail-closed `PlatformPermissionEvaluator`; HIGH/CRITICAL permissions require MFA no older than five minutes at point of use.
- Bounded controller/read API, operator-role assignment/revocation, tenant lifecycle transitions, support-grant governance and one metadata-only support consumer.
- Unit, MySQL, controller and HTTP security test foundations.

**Not complete**
- No platform login HTTP adapter or end-to-end TOTP enrollment/confirmation/revocation, challenge/step-up or recovery HTTP flow.
- No confirmed concrete production `PlatformLoginThrottlePort` implementation; credential authentication is a plain use case, not wired into HTTP.
- Complete least-privilege permission matrix for all six roles is not established; V33 seeds only the reserved `PLATFORM_OWNER` mapping.
- No controlled first Platform Owner provisioning path. V34 remains `NOT_STARTED`.
- No complete operator invitation/activation/suspension/disable lifecycle API.
- No Central Identity, Central Platform console, global audit service or WMS product adapter.

## 1. Source-confirmed API

`PlatformControlPlaneController` under `/api/platform/v1` exposes 11 route shapes:

| Capability | Routes | Service |
|---|---|---|
| Operator inventory | GET `/operators`, GET `/operators/{operatorPublicId}` | `PlatformControlPlaneReadService` |
| Tenant inventory | GET `/tenants`, GET `/tenants/{tenantPublicId}` | `PlatformControlPlaneReadService` |
| Role governance | POST `/operators/{operatorPublicId}/roles`, DELETE `/operators/{operatorPublicId}/roles/{roleCode}` | `PlatformOperatorRoleAdministrationService` |
| Tenant lifecycle | POST `/tenants/{tenantPublicId}/lifecycle-transitions` | `PlatformTenantLifecycleApplicationService` |
| Support grants | POST `/support-grants`, POST approve/reject/revoke | `PlatformSupportGrantService` |
| Scoped support read | GET tenant/grant metadata | `PlatformSupportTenantMetadataReadService` |

Controller DTOs do not accept actor IDs. Services derive the actor from `PlatformAuthenticatedPrincipal` and re-check persisted permissions. Read projections are bounded (default 25, maximum 100), status-filter allowlisted, use canonical UUID detail identifiers and mask operator email; password hashes, MFA secrets, recovery material and token state are excluded.

## 2. Authentication and route security

- `PlatformSecurityConfiguration` is ordered at `@Order(0)`, matches `/api/platform/v1/**`, is stateless and bearer-token-only, and requires authentication for every route.
- It is conditional on `wms.platform.security.jwt.enabled=true`; default is false. When disabled, the WMS catch-all security chain denies requests rather than exposing platform routes.
- Platform JWT uses a separate decoder/configuration, issuer, audience, key ID and token-purpose profile. Converter rechecks active/verified operator state and credential version. Principal is tenant-free and receives no authorities.
- Repository source cannot prove deployed platform and tenant private keys are distinct or correctly rotated; deployment secret references require separate operational verification.
- `PlatformCredentialAuthenticationService` normalizes platform email, checks password/ACTIVE/verified state, uses dummy verification for unknown users and malformed hashes, and conditionally records successful authentication against current credential version.
- The credential use case explicitly has no HTTP adapter or automatic Spring composition.
- `PlatformLoginThrottlePort` is only an interface requiring platform-domain-separated, fail-closed throttling. No concrete production adapter was found.
- Token issuance requires a recent successful MFA timestamp, but TOTP enrollment, confirmation, disable/revocation, challenge, step-up and recovery orchestration/HTTP endpoints were not found. MFA persistence and replay watermark do not prove an end-to-end MFA lifecycle.

**Classification:** authentication/MFA is a feature-completeness gap, not a demonstrated bypass. Keep platform JWT disabled until the approved login/MFA/throttle flow is implemented and tested.

## 3. Six-role authorization governance

Role vocabulary: `PLATFORM_OWNER`, `PLATFORM_ADMIN`, `PLATFORM_SUPPORT`, `PLATFORM_BILLING_ADMIN`, `PLATFORM_SECURITY_ADMIN`, `PLATFORM_AUDITOR`.

V29 seeds role and permission catalogues. V33 explicitly seeds the reviewed initial `PLATFORM_OWNER` permission mapping. The existence of the other five role records does not establish effective grants; their complete role-to-permission policy remains unapproved/unimplemented.

`PlatformPermissionEvaluator` resolves current active operator → assignment → role → permission state on each use. It denies malformed input, missing grants and data-access failures. HIGH/CRITICAL grants require a non-future MFA timestamp no older than five minutes.

`PlatformOperatorRoleAdministrationService` derives the actor from security context, requires `PLATFORM_OPERATOR_ROLE_ASSIGN`, rejects self-assignment/self-revocation and routine `PLATFORM_OWNER` assignment/revocation, requires active verified actor and target, enforces delegation ceiling, validates optional expiry and writes audit transactionally.

Remaining gaps: approve the full six-role least-privilege matrix and separation-of-duties policy; verify delegation under concurrent updates; add HTTP-level missing-permission, stale-MFA, inactive-operator and authorization-store-failure tests for each route family. Do not add role-permission editing endpoints before governance policy is approved.

## 4. Tenant lifecycle

The service supports SUSPEND, REACTIVATE and CLOSE with action-specific permissions, actor derived from security context, canonical tenant/operation UUIDs, reason and action-specific confirmation, and transactional platform audit for newly applied transitions.

The non-web command runner's operator reference is an audit label, not verified authenticated identity; do not treat it as a secure administrative API or Central Platform identity.

The API contract requires duplicate operation-reference semantics (same payload idempotent; changed payload rejected). Exact MySQL/concurrency and audit-cardinality evidence must be verified before this is considered complete.

## 5. Support grants

Only `TENANT_METADATA_READ` has a verified production consumer.
- Request/approve/reject/revoke use separate permissions; approval requires a different operator from requester.
- Grant duration is at most four hours.
- Access evaluator checks current authenticated operator, active verified status, exact tenant/grant/scope, approved state, start/expiry, revocation, current persisted permission and fresh MFA.
- Relevant authorization rows are locked and support access is audited in the same caller transaction.
- No warehouse, inventory, receiving, picking, packing, shipping, customer identity, financial or mutation support access is established.

No support-scope expansion or impersonation should occur without a dedicated consumer, permission mapping, transactional audit and positive/negative MySQL tests.

## 6. Bootstrap and operator lifecycle

V34 initializes `platform_owner_bootstrap_state` as `NOT_STARTED`; it does not create an operator, assign a role, expose an endpoint or store enrollment credentials. `WmsPlatformBootstrapService` creates a tenant owner, not a platform operator.

No controlled first-owner provisioning operation or complete operator invitation/activation/suspension/disable HTTP lifecycle was found. This audit does not create accounts, role assignments or credentials.

First-owner bootstrap remains blocked until a reviewed one-time procedure exists, authentication/MFA/throttling are complete, bootstrap state is consumed exactly once transactionally, audit is durable and recovery/rotation are tested. Actual provisioning requires explicit user approval.

## 7. Verification evidence and limits

Reviewed: `PlatformPermissionEvaluatorTest`, `PlatformCredentialAuthenticationServiceTest`, `PlatformOperatorRoleAdministrationServiceTest`, platform JWT token/converter and trust-domain tests, `PlatformControlPlaneControllerTest`, `PlatformControlPlaneHttpSecurityTest`, `PlatformOperatorPersistenceMySqlIntegrationTest`, support-grant evaluator tests and `PlatformSupportTenantMetadataReadMySqlIntegrationTest`.

HTTP evidence includes anonymous rejection, tenant-principal rejection and authenticated platform-principal reachability. Controller tests verify DTO-to-service delegation. Because controller tests mock application services, they do not prove persisted permission enforcement; that resides in the services and requires separate negative tests.

Current evidence is not a complete matrix across all 11 route shapes, permission codes, MFA freshness, authorization-store failures, validation, idempotency conflicts, audit-write failures and concurrent role/lifecycle/support actions. MySQL tests cover selected persistence and support-read boundaries, not every governance transition.

## 8. Gap register

| ID | Finding | Classification | Priority | Next action |
|---|---|---|---|---|
| CAP009-F01 | Login HTTP adapter and end-to-end MFA/recovery/step-up absent | Feature gap | P0 | Design isolated security slice |
| CAP009-F02 | No confirmed concrete production login-throttle adapter | Feature/security gap | P0 | Trace composition; implement fail-closed adapter and abuse tests |
| CAP009-F03 | Six-role permission matrix absent except reserved Owner mapping | Product decision + feature gap | P0 | Propose matrix for approval; do not seed grants |
| CAP009-F04 | First-owner bootstrap NOT_STARTED; no one-time provisioning path | Feature/security gap | P0 | Design gated bootstrap; no credentials without approval |
| CAP009-F05 | Authenticated negative HTTP permission/MFA matrix incomplete | Verification gap | P0 | Add route-family tests using persisted state |
| CAP009-F06 | Lifecycle operation-reference idempotency/concurrency evidence incomplete | Verification gap | P0 | Inspect service/MySQL tests and add bounded coverage |
| CAP009-F07 | Operator invite/activation/suspend/disable lifecycle absent | Feature gap | P1 | Define lifecycle and delivery contract |
| CAP009-F08 | Deployed key separation/rotation not provable from source | Operational verification gap | P1 | Verify deployment references/runbook without exposing secrets |
| CAP009-F09 | Central Identity/Platform console/product adapter absent | Architecture/integration gap | P2 | Defer until central contracts and Stage 16 gate |
| CAP009-F10 | Billing role exists without billing workflows | Dormant catalogue / feature gap | P2 | Keep dormant until billing scope approved |

## 9. Safety boundaries and next sequence

- Do not enable platform JWT in production based only on the management API.
- Do not provision the first Platform Owner, create credentials, send invitations or change production roles during this audit.
- Do not assign grants to the five non-owner roles before approval of the complete matrix.
- Do not expand support scopes or add operational-data access.
- Do not treat command-runner operator-reference strings as authenticated identity.
- Keep Central Identity and Central Platform as future integration boundaries; this CAP-009 audit contains no cross-product implementation.

Next: (1) trace lifecycle idempotency and MySQL concurrency coverage; (2) build route-to-permission-to-test matrix for all route shapes; (3) reconcile auth docs and define smallest safe login/MFA/throttle slice; (4) prepare six-role matrix for approval; (5) keep bootstrap gated.

**CAP-009 remains IN PROGRESS.** No runtime, migration, secret, role grant, account or credential changes are part of this audit.
