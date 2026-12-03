# CAP-009 — Platform Administration Source and Verification Audit

**Date:** 2026-12-01
**Baseline:** WMS `main` after CAP-008 PR #490
**Status:** IN PROGRESS — WMS-local control-plane inventory completed. Platform login throttle persistence now has an isolated MySQL adapter behind opt-in configuration; login HTTP/MFA, bootstrap, role policy and authorization verification gaps remain.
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
- Post-audit update: PR #531 merged V37 and a platform-specific MySQL `PlatformLoginThrottlePort` adapter with domain-separated HMAC buckets behind opt-in configuration. Credential authentication remains a plain use case and is not wired into HTTP.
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
- It is conditional on `wms.platform.security.jwt.enabled=true`; default is false. When disabled, requests fall through to the WMS catch-all chain: if `wms.security.jwt.enabled=false`, that chain denies all requests; if WMS JWT is enabled, it requires a WMS bearer token. In the latter mixed-property case, platform application services must reject the non-platform principal and re-evaluate persisted platform permissions. This service-layer boundary is source-confirmed, but the mixed-property path still needs end-to-end HTTP+MySQL negative tests.
- Platform JWT uses a separate decoder/configuration, issuer, audience, key ID and token-purpose profile. Converter rechecks active/verified operator state and credential version. Principal is tenant-free and receives no authorities.
- Repository source cannot prove deployed platform and tenant private keys are distinct or correctly rotated; deployment secret references require separate operational verification.
- `PlatformCredentialAuthenticationService` normalizes platform email, checks password/ACTIVE/verified state, uses dummy verification for unknown users and malformed hashes, and conditionally records successful authentication against current credential version.
- The credential use case explicitly has no HTTP adapter or automatic Spring composition.
- At the original 2026-12-01 audit checkpoint, `PlatformLoginThrottlePort` had no concrete production adapter. Post-audit PR #531 adds `MySqlPlatformLoginThrottleAdapter` and `PlatformLoginThrottleKeyHasher`; see section 13 for implementation and evidence boundary.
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
| CAP009-F02 | Platform-specific MySQL login-throttle adapter and domain-separated HMAC buckets are implemented behind opt-in configuration; platform login composition and deployed policy/secret activation remain unverified | Partially implemented / operational verification | P0 | Pass MySQL abuse/concurrency tests; compose into reviewed login flow later; verify dedicated secret and policy through deployment without exposing values |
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


## 10. Route-to-permission-to-test reconciliation (after PR #492)

**Baseline:** main includes PR #492 (`b5b8ef9d2b3d08f36a11acdad89f57cee55c89a`). This is a source/test inventory, not a security certification.

### Route families and current evidence

| Route family | Permission/service boundary | HTTP evidence currently identified | Remaining proof |
|---|---|---|---|
| Operator list/detail | `PLATFORM_OPERATOR_READ`; `PlatformControlPlaneReadService` | Operator list/detail authenticated reachability and controller delegation | Persisted missing permission, inactive/unverified operator, evaluator outage, projection isolation, malformed/canonical ID denial |
| Tenant list/detail | `PLATFORM_TENANT_READ`; `PlatformControlPlaneReadService` | Tenant list/detail reachability and delegation; anonymous/tenant-token rejection | Persisted missing permission, inactive operator, evaluator outage, tenant status/query validation and safe foreign-ID concealment |
| Operator role assign/revoke | `PLATFORM_OPERATOR_ROLE_ASSIGN`; `PlatformOperatorRoleAdministrationService` | Tenant-token rejection for assignment route; controller delegation/unit/service evidence exists | Authenticated HTTP denial with persisted missing grant; self-action, owner-role protection, delegation ceiling, expiry and audit rollback at integration boundary |
| Tenant lifecycle SUSPEND | `PLATFORM_TENANT_SUSPEND`; lifecycle application service | Tenant-token command rejection; service and MySQL lifecycle tests | Authenticated permission denial, actor derivation, payload-bound operation reference, audit rollback, concurrent transition behavior |
| Tenant lifecycle REACTIVATE | `PLATFORM_TENANT_REACTIVATE`; same service/action-specific permission | Same command boundary | Same denial/failure/concurrency evidence scoped to action |
| Tenant lifecycle CLOSE | `PLATFORM_TENANT_CLOSE`; same service/action-specific permission | Same command boundary | Same denial/failure evidence scoped to action and confirmation invariants |
| Support grant request | `PLATFORM_SUPPORT_GRANT_CREATE`; `PlatformSupportGrantService.requestGrant` | Tenant-token rejection for support-grant request; controller delegation | Persisted permission denial, scope allowlist rejection, request audit rollback and HTTP validation |
| Support grant approve/reject | `PLATFORM_SUPPORT_GRANT_APPROVE`; approve/reject service operations | Service/controller-level coverage; no complete route-specific denial evidence | Missing permission, requester cannot approve own grant, grant state/race/audit rollback through HTTP+MySQL |
| Support grant revoke | `PLATFORM_SUPPORT_GRANT_REVOKE`; revoke operation | Service/controller-level coverage | Missing permission, approved/active grant state checks, audit rollback and revoke race |
| Scoped tenant metadata read | `PLATFORM_TENANT_METADATA_READ` + active approved `TENANT_METADATA_READ`; metadata consumer | Consumer/service MySQL permission and scope tests; route boundary not comprehensive | Authenticated HTTP negative matrix for wrong tenant/grant/operator, stale MFA, revoked/expired grant and data-store outage |

### Test-layer interpretation

- `PlatformControlPlaneHttpSecurityTest` is a `@WebMvcTest` with mocked application services. It proves filter/controller boundary behavior and request delegation for selected routes, not persisted permission evaluation.
- Existing platform evaluator and application-service tests prove selected persisted permission and governance rules at their own layer. Selected MySQL tests prove persistence and tenant/scope behavior for specific cases.
- Anonymous rejection, tenant-principal rejection and successful platform-principal reachability are useful boundary tests, but they are not the complete negative matrix. A 401/403 at the mocked HTTP boundary does not substitute for an integration test with persisted operator/role/permission/MFA state.
- PR #492 is merged. Its MySQL lifecycle test binds an operation reference to the persisted tenant, event/action, normalized actor and normalized reason; same-reference requests with changed reason or actor are rejected and are asserted not to increase tenant version or audit-row count. This closes the changed-payload retry regression case. The new concurrent MySQL integration test releases two identical SUSPEND requests against the same tenant and operation reference together, then asserts exactly one state-version increment and one audit row (one call is newly applied and the other is an idempotent replay). This is evidence for the identical-request race; it does not prove conflicting concurrent payload ordering or every audit-failure rollback point.

### Safest next implementation slice

Build one integration-test fixture using real platform authorization persistence/evaluation and the actual application service, then cover one route-family representative per permission-risk class before expanding to every route. Prefer explicit negative cases (no assignment, inactive/unverified operator, stale/future MFA for HIGH/CRITICAL, permission-store failure) and verify zero mutation/audit side effects. Keep platform JWT disabled and bootstrap/role policy unchanged. If the existing test harness cannot provide a real authenticated platform principal plus persisted state without broad wiring changes, first document the harness gap and propose the minimal isolated test configuration; do not weaken production configuration to make tests pass.

**CAP-009 remains IN PROGRESS.** Route/service permissions exist; complete persisted-permission HTTP/MySQL denial evidence is still a verification gap, not a demonstrated authorization bypass.


## 11. Additional persisted authorization denial evidence (PRs #494 and #495)

- PR #494 adds MySQL-backed read-service denial tests for operators whose persisted state is SUSPENDED or whose email verification timestamp is absent, even when the target role permission is granted.
- PR #495 makes the permission-risk MySQL test deterministic with a fixed UTC clock and verifies HIGH/CRITICAL permissions reject future MFA timestamps as well as missing/stale proofs. It also exposes the explicit-clock constructor for deterministic test configuration; runtime construction continues to use UTC system clock.
- The evaluator unit suite already verifies DataAccessException from the authorization query returns false. The new service-boundary test uses the real evaluator with an unavailable mocked JDBC store and asserts PlatformControlPlaneReadService throws AccessDeniedException before issuing a protected tenant-list query.
- These tests strengthen service/evaluator denial evidence. They do not constitute a complete authenticated HTTP denial matrix across every route, and do not authorize platform JWT enablement or bootstrap.


## Concurrent tenant lifecycle idempotency evidence

- The MySQL integration test starts two service calls concurrently with the same tenant, SUSPEND action, operation reference, normalized reason, and actor reference.
- It asserts one result is newly applied and the other is an idempotent replay, the tenant is SUSPENDED, the tenant version increments exactly once, and exactly one audit event exists for the operation reference.
- This verifies the identical-request race under the MySQL-backed service transaction boundary. It does not establish ordering for conflicting concurrent payloads or inject failures at every audit/commit boundary.


## 12. Persisted role-governance denial side-effect evidence

- A new MySQL 8.4/Testcontainers integration test authenticates an active, verified platform operator with no persisted `PLATFORM_OPERATOR_ROLE_ASSIGN` grant.
- It invokes both role assignment and role revocation through the actual `PlatformOperatorRoleAdministrationService`, using persisted target operators and roles.
- Both operations must be denied. The test asserts the role-assignment row count is unchanged, the pre-existing target assignment remains active, the proposed assignment is absent, and no platform audit row is written for either operation reference.
- This is persisted service-boundary evidence for role-governance denial and side-effect suppression. It is not yet an authenticated MockMvc route test; the HTTP security test still uses mocked application services and proves route authentication/delegation rather than persisted permission denial.


## 13. Platform login-throttle persistence foundation — implementation in progress

V37 adds a platform-only `platform_login_throttle_buckets` table. `MySqlPlatformLoginThrottleAdapter` implements the existing platform throttle port using a dedicated HMAC domain prefix, separate key version and isolated bucket namespace. Account email and numeric source IP are not stored in plaintext. Source windows and account failure/cooldown policy are required deployment properties rather than silently chosen defaults.

The adapter counts denied source attempts durably, applies account cooldown after the configured consecutive failure threshold, clears account failures only after successful credential authentication, and rejects attempt-token reuse or tokens issued by another adapter instance. MySQL 8.4 tests cover source limits, account cooldown, successful reset, source-history retention, concurrent failure increments and digest-only persistence. Hasher tests verify separation from tenant WMS throttle identifiers.

**Evidence boundary:** this closes the missing adapter implementation slice, not platform login readiness. The credential-authentication use case is still not composed into a login HTTP service, and no platform login/MFA endpoints, bootstrap operator, production secret, or runtime enablement are added. Keep the throttle feature disabled until its complete authentication flow and operational policy are reviewed.
