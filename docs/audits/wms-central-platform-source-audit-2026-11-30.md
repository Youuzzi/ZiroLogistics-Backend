# WMS Central Platform Source Audit

**Audit date:** 2026-11-30
**Source checkpoint:** `3491613f5d8f0596ee6b435359bd5d9ae259bbb5` (after focused source changes #445, #446 and #448; this is a historical 2026-11-30 source snapshot. Later source PR #531 adds the opt-in platform MySQL login-throttle adapter; see the [CAP-009 audit addendum](wms-platform-administration-cap009-audit-2026-12-01.md) and [current reconciliation](backend-documentation-reconciliation-2026-12-04.md).)
**Repository:** `Youuzzi/ZiroLogistics-Backend`
**Scope:** WMS repository source, migrations, properties, current architecture/security contracts and known tests. This is not a runtime deployment attestation. POS and CMS are not audited.

## 1. Executive findings

WMS contains a substantial but incomplete platform control-plane foundation. The platform operator model is separate from WMS tenant users/memberships in code and schema, but it is physically deployed in the WMS runtime and WMS database today. It must be treated as a transitional implementation, not as the final owner of global ZiroCraft operator identity.

The source contains six platform role rows, a platform permission catalogue, operator persistence, MFA/recovery persistence, authentication-event and audit tables, platform JWT components, a dedicated platform filter chain, permission evaluation, role governance, tenant lifecycle governance, support grant governance, a versioned HTTP controller and bounded operator/tenant inventory reads.

Important gaps: no Central Identity issuer/service; platform authentication orchestration and MFA/recovery HTTP lifecycle are incomplete; role-to-permission mappings for all six roles are not proven complete (V33 explicitly seeds initial policy for PLATFORM_OWNER); the first Platform Owner bootstrap is schema-only and NOT_STARTED; only TENANT_METADATA_READ has a verified support consumer; no Central Platform console; no product adapters or cross-product audit ingestion; billing is not implemented.

## 2. Capability status register

| Capability | Status | Evidence and qualification |
|---|---|---|
| Platform operator table/repository | IMPLEMENTED | V29 `platform_operators`; `PlatformOperatorRepository`; MySQL persistence integration test |
| Separate platform roles/permissions/assignments | IMPLEMENTED | V29 `platform_roles`, `platform_permissions`, `platform_operator_roles`, `platform_role_permissions` |
| Six agreed internal platform role codes present in WMS | IMPLEMENTED | V29 seeds all six codes; global cross-product canonical ownership remains DOCUMENTED ONLY |
| Complete permission policy for six roles | PARTIAL | V29 permission catalogue and V33 initial PLATFORM_OWNER mapping; other five role mappings not established by reviewed seed |
| Platform MFA/recovery schema | IMPLEMENTED | V29 has MFA credential, recovery-code and authentication-event tables; V35 adds the persisted TOTP replay watermark on platform operator credentials |
| Platform MFA authentication lifecycle | PARTIAL | Credentials/token primitives exist; enrollment, TOTP confirmation, recovery, challenge, step-up and HTTP composition are incomplete |
| Platform credential authentication | PARTIAL | `PlatformCredentialAuthenticationService` exists as use case; no confirmed production HTTP adapter or concrete login-throttle adapter |
| Platform JWT issuance | PARTIAL | `PlatformJwtTokenService` issues short-lived access token when given recent MFA timestamp; service is conditional on platform JWT property |
| Platform JWT validation/filter chain | PARTIAL | Dedicated decoder/config, platform claims and stateless `/api/platform/v1/**` chain; disabled by default; deployed distinct key material is not verified by repository inspection |
| Persisted platform permission evaluator | IMPLEMENTED | `PlatformPermissionEvaluator` checks current DB grants; denies missing grants/data errors; HIGH/CRITICAL requires MFA within five minutes |
| Operator role governance | IMPLEMENTED | No self-assignment, no routine PLATFORM_OWNER assignment/revocation, delegation ceiling, active/verified operator checks, optional expiry and audit |
| Tenant lifecycle governance | IMPLEMENTED | `PlatformTenantLifecycleApplicationService` actor derives from platform principal and permission is checked per action |
| Platform HTTP management API | PARTIAL | `PlatformControlPlaneController` and `PlatformControlPlaneReadService`; route security and service authorization exist; not a full product-management API |
| Platform read inventory | IMPLEMENTED | Bounded operator/tenant read projections and safe metadata; PR #434 adds tests and merged APIs |
| Support grant request/approve/reject/revoke | IMPLEMENTED | Persisted grants, separate approval, tenant binding, max four-hour duration, audit |
| Support grant scope enforcement | PARTIAL | Evaluator enforces exact grant/tenant/operator/scope/time/MFA/current permission; only metadata read consumer exists |
| Support data access to WMS operations | NOT IMPLEMENTED | No inventory, shipment, warehouse, customer identity or mutation consumer |
| Platform audit persistence | IMPLEMENTED | V29 platform audit/authentication event tables and transactional service audit writes |
| Cross-product immutable audit platform | DOCUMENTED ONLY | No central ingestion, tamper-resistant external sink or product adapter in this repository |
| First Platform Owner bootstrap | PARTIAL | V34 state table starts NOT_STARTED; no operator, enrollment endpoint or credential is created |
| Central Identity / OIDC issuer | NOT IMPLEMENTED | No central issuer/source of truth |
| Central Platform Console | NOT IMPLEMENTED | No console in this backend |
| Product Management API adapter | DOCUMENTED ONLY | Current platform API is WMS-local, not a canonical adapter for other products |
| Billing/subscription/payment | NOT IMPLEMENTED | Billing role code/permissions are not functional billing capability |
| POS/CMS compatibility | DOCUMENTED ONLY | Architecture contract only; those repositories have not been audited |

## 3. Source-backed implementation details

### 3.1 Identity and role persistence

V29 `V29__create_platform_control_plane_identity.sql` creates platform-specific operator, role, permission, assignment, role-permission, MFA credential, recovery-code, authentication-event and platform-audit tables. The role seed contains exactly:

- `PLATFORM_OWNER`
- `PLATFORM_ADMIN`
- `PLATFORM_SUPPORT`
- `PLATFORM_BILLING_ADMIN`
- `PLATFORM_SECURITY_ADMIN`
- `PLATFORM_AUDITOR`

This is a WMS-local copy/instance today. It is not yet a shared central role catalogue across products. V33 seeds the reviewed initial permission mapping for `PLATFORM_OWNER`; do not infer equivalent complete permission mappings for the other five roles. Role names alone do not confer permission.

V34 creates `platform_owner_bootstrap_state` and initializes it as `NOT_STARTED`. The migration explicitly does not create an operator, assign a role, expose an endpoint or store plaintext enrollment credentials. V35 adds `last_accepted_time_step` to `platform_operator_mfa_credentials` with an enrollment consistency check; it is schema support for monotonic replay protection, not proof that a complete operator MFA enrollment/verification HTTP lifecycle exists. No bootstrap is performed by this audit.

### 3.2 Authentication and security

- `PlatformCredentialAuthenticationService` is a platform-specific credential use case.
- `PlatformJwtTokenService` issues a 10-minute platform access token only when supplied a successful MFA timestamp no older than five minutes.
- `PlatformJwtAuthenticationConverter` requires platform subject, credential-version claim, MFA marker/timestamp, and rechecks current active/verified operator state and credential version.
- Platform principal is tenant-free and has no authorities attached by the converter. Authorization must be resolved from current persisted permissions.
- `PlatformSecurityConfiguration` creates an ordered, stateless `/api/platform/v1/**` filter chain with a dedicated platform decoder.
- `application-wms.properties` sets `WMS_PLATFORM_JWT_ENABLED=false` by default and requires a separate issuer, audience, key ID and PEM configuration. Repository inspection cannot prove production key material is distinct from tenant keys; deployment secret verification is required.

The platform authentication flow is not complete: no confirmed production login HTTP adapter, TOTP enrollment/verification orchestration, recovery endpoint, challenge/step-up endpoint, or concrete production throttle adapter was found in this audit. Token issuance requiring an MFA timestamp does not prove that the MFA proof lifecycle exists.

### 3.3 Authorization and role governance

`PlatformPermissionEvaluator` queries active operator assignments, active roles and active permission grants from persistence at point of use. It denies when a permission is missing or a database lookup fails. HIGH/CRITICAL permissions require MFA no older than five minutes.

`PlatformOperatorRoleAdministrationService` derives the actor from the security context, checks `PLATFORM_OPERATOR_ROLE_ASSIGN`, prevents self-assignment/self-revocation and routine assignment/revocation of `PLATFORM_OWNER`, enforces the delegation ceiling (the actor may delegate only permissions they currently hold), checks active/verified operators, supports future expiry and writes audit in the same transaction.

The existence of the six roles does not prove that the role-permission matrix is complete or reviewed for every role. A policy matrix and explicit permission catalogue review remain required.

### 3.4 Platform API and tenant lifecycle

`PlatformControlPlaneController` is a production controller under `/api/platform/v1`. It includes:
- operator list/detail;
- tenant list/detail;
- operator role assignment/revocation;
- tenant lifecycle transitions;
- support grant request/approve/reject/revoke;
- scoped support tenant metadata read.

The dedicated platform filter chain authenticates the route family; services must continue to re-evaluate current persisted permission. `PlatformControlPlaneReadService` provides bounded, safe projections. These routes are not yet a complete Central Platform API and do not implement product registration, plan/billing, global health, external product adapters or central identity.

Tenant lifecycle service operations are platform-governed; the product tenant lifecycle remains WMS-owned. A legacy command runner/operator-reference path must not be treated as authenticated Central Platform identity unless it derives a verified platform principal.

### 3.5 Support grants and data access

Support grant governance has independent approval, rejection, revocation, tenant binding, a four-hour maximum and audit. `PlatformSupportGrantAccessEvaluator` checks current authenticated platform operator, exact tenant and grant, approved state, start/expiry, revocation, active tenant/operator, exact scope, fresh MFA and current `PLATFORM_TENANT_METADATA_READ` permission. It locks authorization rows and writes an access audit within the caller transaction.

Only `PlatformSupportTenantMetadataReadService` is the verified production consumer. It returns a deliberately limited tenant metadata projection. No support grant grants warehouse/inventory/receiving/shipping/picking/packing, POS sales, customer identity, financial or mutation access. Other schema enum scopes must remain unavailable until each has a dedicated consumer and real integration tests.

### 3.6 Audit and observability

WMS has `platform_audit_events` and `platform_authentication_events` persistence. Role changes, lifecycle transitions and support-grant actions are designed to write transactional audit events. Support data reads are separately audited. This is not equivalent to a central cross-product audit service, immutable external evidence store, central incident platform or complete correlation propagation across all products.

## 4. Ownership and extraction boundary

| Concern | Current WMS owner | Long-term owner |
|---|---|---|
| WMS customer users and memberships | WMS database / WMS runtime | WMS |
| WMS tenant roles and permissions | WMS authorization | WMS |
| Warehouse data and workflows | WMS database / WMS services | WMS |
| WMS product audit | WMS audit | WMS, with controlled central evidence export |
| Global internal operator identity | WMS-local platform schema/use cases (transitional) | Central Identity |
| Agreed six-role vocabulary and global role policy | WMS-local V29/V33 foundations (transitional) | Central Platform |
| Platform-wide tenant/product governance | Partial WMS platform services | Central Platform via product adapters |
| Scoped WMS support data read | WMS metadata consumer | Central grant policy + WMS local adapter enforcement |
| Global audit/incident oversight | Not implemented centrally | Central Platform, fed by product evidence |

Do not connect Central Platform to WMS MySQL. Extraction must preserve WMS tenant identities, roles, permission checks and operational availability.

## 5. Documentation/source drift register

The following existing documents contain statements that are stale relative to the current source baseline:

1. `docs/architecture/platform-administration-and-operations.md` identifies the production controller, bounded management routes and metadata-only support consumer; the API inventory must remain aligned with controller source as routes change.
2. `docs/architecture/platform-authorization-contract.md` and `docs/architecture/platform-administration-implementation-plan.md` describe WMS-local authorization and management behavior, not a final cross-product policy or Central Platform adapter contract.
3. `docs/audits/platform-http-api-readiness-2026-11-28.md` and `docs/audits/platform-control-plane-review-2026-11-27.md` predate the controller/read API work and are explicitly marked historical snapshots, not current status.
4. Older lane and security audits predate PRs #433/#434 (recovery-code and platform read API), #437 (foreign-tenant membership assignment rejection for picking/packing), #445 (inventory master-data barcode and nested lot/UOM read isolation), #446 (platform API safe error fallback), and #448 (mixed-tenant picking serial confirmation rejection). They are historical evidence and must not override these narrowly scoped mainline results.

Document ownership is explicit: the Central Platform integration architecture owns cross-product principles and product readiness; this source audit owns WMS source-backed implementation facts; WMS administration/authorization documents own WMS-local implementation detail. Historical audit snapshots are retained and labeled, not silently deleted.

## 6. Test and CI evidence boundary

Repository evidence includes:
- `PlatformOperatorPersistenceMySqlIntegrationTest`;
- `PlatformPermissionEvaluatorTest`;
- `PlatformOperatorRoleAdministrationServiceTest`;
- platform JWT converter/token tests;
- platform filter-chain and HTTP security tests;
- `PlatformControlPlaneControllerTest` and platform HTTP security tests;
- support-grant evaluator unit tests and `PlatformSupportTenantMetadataReadMySqlIntegrationTest`;
- bounded operator/tenant read tests from PR #434.

These prove only the tested code paths. They do not prove production secrets are distinct, Central Identity exists, all six role policies are complete, the first owner is provisioned, all authentication/MFA flows work end-to-end, or every product adapter is secure. CI must be checked on the exact PR head before merging documentation or implementation changes; this document itself is not test evidence.

## 7. Required next steps

1. Keep WMS Stage 16 P0 security work as the active implementation priority.
2. Keep canonical platform architecture, authorization and implementation-plan documents synchronized with this audit; retain explicit historical labels on superseded snapshots.
3. Review and approve the complete six-role permission matrix; no implicit permission inheritance.
4. Complete platform authentication/MFA/recovery orchestration and login throttling before any bootstrap.
5. Verify deployed platform and tenant signing keys are distinct without exposing secrets.
6. Keep V34 bootstrap state NOT_STARTED until explicit approval and a secure enrollment implementation.
7. Define Central Identity and Central Platform contracts without moving identities yet.
8. Implement WMS product management adapter only after Stage 16 and explicit scope approval.
9. Audit POS and CMS independently in their own repositories before cross-product implementation.
