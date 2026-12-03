# Stage 16 — Tenant MFA and Platform Support/Bootstrap Source Audit (2026-11-30)

**Source checkpoint:** `main` at `34d5f88cc9e4474ba1a5bb04e8519d4011a74172` (historical 2026-11-30). **Post-audit update (2026-12-04):** PR #524 adds tenant TOTP enrollment start/confirmation and one-time recovery-code issuance foundations; PR #527/#529 add step-up purpose/challenge persistence foundations. Action-time C1 proof consumption, full recovery flow and tenant MFA HTTP orchestration remain incomplete. See the [current Tenant MFA contract](../security/tenant-mfa-and-step-up-authentication-contract.md) and [current reconciliation](backend-documentation-reconciliation-2026-12-04.md).
**Status:** Source-reviewed; P0.1, P0.3, P0.4 and P0.5 remain open/partial. This is not a security certification.
**Scope:** Tenant MFA composition and HTTP exposure; platform support-grant lifecycle and point-of-use enforcement; platform permission evaluation; first-operator bootstrap boundary.

## Executive findings

| Area | Current evidence | Disposition |
|---|---|---|
| Tenant TOTP primitives | Key-ring/TOTP service and opt-in runtime configuration | Implemented foundation |
| Factor lifecycle | MySQL pending/active/revoked adapter and opt-in persistence configuration | Persistence foundation; no complete user-facing flow |
| Password reauthentication | Purpose-bound, five-minute grant service with current account/membership/credential checks and durable throttle wiring | Service foundation; no authenticated MFA HTTP flow |
| Recovery codes | Keyed digest storage and atomic one-time consumption adapter | Persistence implemented; user recovery flow incomplete |
| Step-up proof | Purpose/identity/credential-bound MySQL storage adapter with transaction requirement and one-time consumption | Storage implemented; no production orchestrator/caller found |
| Support grants | Request/decision/revocation service, exact scope allowlist, point-of-use evaluator, metadata-only consumer | Narrow capability implemented; no general support proxy |
| Platform permission | Current persisted permission query, deny on missing/error, HIGH/CRITICAL fresh-MFA gate | Implemented evaluator; platform authentication/MFA orchestration incomplete |
| First Platform Owner | Bootstrap-state/token schema and token service exist; WMS bootstrap command creates tenant owner only | First platform operator provisioning remains incomplete |

## 1. P0.1 — Tenant MFA

### Verified source evidence

- `WmsTenantMfaRuntimeConfiguration` is opt-in under `wms.security.tenant-mfa.enabled=true`; it composes the key ring and TOTP service. Key material is Base64-configured, versioned and validated.
- `WmsTenantMfaFactorPersistenceConfiguration` is also opt-in and registers `MySqlWmsTenantMfaFactorLifecycleAdapter` and replay protection. The adapter persists pending/active/revoked factor state, locks the active user, rejects a second non-revoked factor, and bounds pending enrollment to ten minutes.
- `WmsTenantMfaReauthenticationConfiguration` composes MySQL grant storage and throttle storage/service. The reauthentication service issues purpose-bound grants with a five-minute TTL and revalidates active user, credential version and selected active membership inside the transaction. Throttle policy is five failures per fifteen-minute window.
- Recovery-code digest storage is implemented by `MySqlWmsTenantMfaRecoveryCodeStorageAdapter`; plaintext recovery codes do not cross the persistence boundary and consumption is atomic/one-time. PR #433 is merged.
- `MySqlWmsTenantMfaStepUpProofStorageAdapter` requires an active caller transaction for both storage and consumption, validates a 32-byte digest and exact user/tenant/membership/credential-version/purpose binding, enforces expiry, and allows one successful consumer. Its purpose allowlist is explicit.
- MFA-related runtime features remain opt-in; do not enable globally on the strength of persistence tests alone.

### Confirmed orchestration gap

The source tree contains the factor lifecycle port/adapter, TOTP service, recovery-code port/adapter, reauthentication grant service and step-up proof port/adapter. A search for `storeProof`/`consumeProof` found only the step-up port and adapter; no production application orchestrator/caller was found. The tree contains no tenant MFA HTTP controller or MFA route mapping.

Consequently, the following end-to-end flow is not established by the current source:
1. authenticated enrollment start and pending-factor issuance;
2. confirmation using replay-safe TOTP and atomic activation;
3. recovery-code generation, display-once and user-initiated one-time consumption;
4. authenticated factor revocation/replacement with reauthentication;
5. step-up proof issuance and consumption coupled to privileged operations;
6. complete audit, rate-limit and HTTP negative-test coverage for the flow.

**Risk:** The persistence and cryptographic pieces are valuable but do not enforce MFA on tenant workflows by themselves. Keep tenant MFA disabled by default and do not claim P0.1 complete.

### Next implementation slices

1. Add a narrowly scoped application orchestrator for enrollment start/confirm/revoke, using the existing factor and replay ports; do not add HTTP endpoints until service-level identity binding and tests pass.
2. Add recovery-code issuance/consume orchestration and ensure plaintext is shown only once.
3. Add step-up proof issuance/consumption orchestration; require same transaction as protected operation and explicit purpose binding.
4. Inventory privileged operations and enforce the proof at each service boundary.
5. Add authenticated HTTP endpoints only after the application contracts and failure semantics are reviewed; include no-side-effect tests and MySQL concurrency coverage.

## 2. P0.3 — Platform support grants

### Verified source evidence

- `PlatformSupportGrantService` derives actor identity from the authenticated platform principal, rechecks persisted permission, validates canonical tenant/operation UUIDs, requires an active tenant and active verified operator, and caps a grant window at four hours.
- Grant request scopes are hard-limited to `TENANT_METADATA_READ`; the other schema scopes cannot be requested until a dedicated production consumer exists.
- Approval/rejection/revocation are explicit actions rather than generic updates. The service writes audit events transactionally.
- `PlatformSupportGrantAccessEvaluator` is `Propagation.MANDATORY`, so the consumer must call it inside the same transaction as the read. It checks the exact operator, tenant, grant, scope, approved/non-revoked/current time window, current persisted `PLATFORM_TENANT_METADATA_READ` permission and MFA freshness (five minutes). Missing rows and data-access failures deny.
- `PlatformSupportTenantMetadataReadService` is the only verified production support consumer. It returns a constrained metadata projection; no warehouse, inventory, shipping, picking, packing or generic tenant-data proxy was found.

### Remaining acceptance work

- Preserve the one-consumer boundary. Do not add new grant scopes without a permission mapping, dedicated consumer, MySQL tests, audit semantics and negative tests.
- Expand HTTP negative tests for request/approve/reject/revoke and metadata reads, including wrong operator, wrong tenant, wrong scope, expired/not-yet-started/revoked grants, stale MFA and permission revocation.
- Keep revocation/expiry race tests at the consumer transaction boundary.

## 3. P0.4/P0.5 — Platform identity, permission and API boundary

- `PlatformPermissionEvaluator` queries current persisted role/permission assignments on each check, requires active/verified operator and active role/permission/assignment, and returns deny on missing grants or `DataAccessException`. HIGH/CRITICAL permission requires MFA no older than five minutes.
- `PlatformControlPlaneController` exposes bounded reads, operator role assignment/revocation, tenant lifecycle transitions and support-grant actions under `/api/platform/v1`. Actor identity is intentionally omitted from request DTOs and derived from the platform security context.
- The platform security chain is separate, stateless and matches `/api/platform/v1/**`; it requires authentication for every matched request and is disabled by default behind `wms.platform.security.jwt.enabled=false`.
- The platform principal is tenant-free. Platform roles must not become tenant permissions and tenant roles must not authorize platform operations.
- Platform Owner bootstrap schema/token foundations exist, but no complete first-operator enrollment/activation flow or production bootstrap account was found. `WmsBootstrapCommandRunner` is an explicitly non-web tenant bootstrap path; it invokes `WmsPlatformBootstrapService` to create the first tenant owner, not a Platform Owner.

### Remaining acceptance work

- Implement a separately reviewed first Platform Owner bootstrap flow: single-use, time-bounded, securely delivered, auditable, MFA activation required, no default password, and no real account created in development.
- Complete platform credential login/MFA orchestration and concrete production throttling before enabling the platform security feature flag.
- Maintain endpoint-specific positive/negative HTTP and MySQL evidence. A controller route existing does not establish the complete P0.5 gate.

## 4. Evidence and boundaries

- Source reviewed at mainline checkpoint `34d5f88`; test class names and schema existence are not treated as proof of full workflows.
- No production account, credential, tenant, support grant or bootstrap token was created.
- No runtime feature flag was enabled.
- No schema or production source changes are proposed by this audit.
- P0.1, P0.3, P0.4 and P0.5 remain partial/in progress; no priority is marked complete.
