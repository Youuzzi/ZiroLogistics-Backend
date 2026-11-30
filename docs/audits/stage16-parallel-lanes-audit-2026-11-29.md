# Stage 16 — Parallel Workstream Audit (2026-11-29)

> **Historical snapshot — not current mainline status.** This audit reflects baseline `a9bf3a40c4b64d849784518a2130756818541cac` and predates merged PRs #433, #434, #437, #438 and #439. Its statements that tenant recovery-code storage had no adapter and that no production platform controller existed describe that earlier source checkpoint only. For current status, use the [Stage 16 master tracker](../roadmap/stage16-master-roadmap-tracker.md), [Tenant MFA contract](../security/tenant-mfa-and-step-up-authentication-contract.md), and [WMS Central Platform source audit](wms-central-platform-source-audit-2026-11-30.md).

**Baseline:** `a9bf3a40c4b64d849784518a2130756818541cac`
**Status:** Audit snapshot only; not a security certification.
**Workstreams:** A — Tenant MFA, B — Tenant isolation, C — Support grants, D — Platform HTTP API.

## Executive disposition

| Lane | Priority | Current disposition | Confirmed boundary / next gate |
|---|---|---|---|
| A — Tenant MFA | P0.1 | PARTIAL / orchestration gap | Crypto, factor/replay persistence primitives, reauthentication grants and schema exist. No production enrollment/recovery/step-up orchestration or tenant MFA HTTP controller was found. |
| B — Tenant isolation | P0.2 | IN PROGRESS | Broad MySQL A/B evidence exists across operational domains. Inventory master-data regression is in PR #410 and Backend CI is still running. Route-to-query coverage remains incomplete. |
| C — Support grants | P0.3 | PARTIAL | One production consumer exists: tenant metadata read. Three other schema/enum scopes have no consumers. PR #411 narrows requestable scopes to the implemented consumer and adds rejection tests. |
| D — Platform API | P0.5 | FOUNDATION ONLY | Dedicated platform security chain, principal, permission evaluator and application services exist. No production platform HTTP controllers/mappings were found. |

## Lane A — Tenant MFA

### Verified implementation evidence

- V31 creates factor, recovery-code, step-up challenge/proof, throttle and tenant security audit tables.
- `WmsTenantTotpService` provides TOTP secret generation, AES-GCM seed encryption/decryption, RFC 6238 verification and provisioning URI generation.
- `WmsTenantMfaFactorLifecyclePort` and `MySqlWmsTenantMfaFactorLifecycleAdapter` implement pending/active/revoked factor persistence. The adapter locks the active user, bounds pending expiry, enforces one non-revoked factor and erases encrypted seed material on revocation.
- `MySqlWmsTenantMfaReplayProtectionAdapter` provides atomic monotonic TOTP time-step acceptance.
- Password reauthentication grant storage/service is implemented and binds grant consumption to user, tenant, membership, credential version and purpose.
- Recovery-code hashing utility exists; it normalizes 128-bit codes and computes keyed, domain-separated HMAC digests.
- MySQL 8.4 tests found: factor lifecycle (5 scenarios), replay protection (4), reauthentication grant storage (4), plus migration and unit tests.

### Confirmed gaps

- No production application orchestrator was found that composes TOTP verification, factor lifecycle persistence and reauthentication grant consumption into an enrollment/confirmation/revocation flow.
- Factor lifecycle adapter is not registered by the current tenant MFA runtime configuration; the runtime configuration wires cryptographic primitives only.
- Recovery-code table and hasher exist, but no production recovery-code storage/consume adapter or lifecycle service was found.
- Step-up challenge/proof tables exist, but no production persistence adapter/service that issues and atomically consumes these proofs was found.
- No tenant MFA HTTP controller or route mapping was found.
- Tenant MFA remains opt-in/disabled by default. Do not enable it globally until the full acceptance gate passes.

### Next acceptance gate

Implement one vertical slice at a time: authenticated enrollment start → encrypted pending factor → confirmation with replay-safe TOTP → recovery-code generation/storage → one-time recovery consumption → factor revocation/replacement. Bind every operation to the persisted user/tenant/membership/credential version, consume reauthentication proof transactionally, write security audit events, and add MySQL 8.4 plus HTTP negative tests. Do not create real users or enable MFA as part of development.

## Lane B — Tenant isolation

### Verified evidence

- The current route inventory records 20 WMS controller classes and 131 mapping annotations, with explicit limitations: it is not a Spring runtime mapping dump and does not prove every route.
- Existing MySQL tenant A/B coverage is present for inbound receiving, inventory posting, outbound/picking/packing, putaway, warehouse/location, reporting, transfers, replenishment, and stock count.
- The cross-tenant verification matrix documents the exact scenarios and scope limitations. It must remain an evidence inventory, not a blanket certification.
- PR #410 reintroduces the inventory master-data A/B Testcontainers suite on top of the fixed main commit. It covers foreign category parents, item/category relationships, identifiers, lots and UOM conversions, with no-side-effect assertions.
- At this audit snapshot, PR #410's Backend CI is still in progress; CodeQL, both OSV checks, DAST and Analyze Java have passed. It must not be merged until Backend CI passes.

### Next acceptance gate

After #410 passes, continue the route-to-query trace for each controller method: caller-controlled IDs, bulk/mixed IDs, nested parent-child ownership, search/count/pagination/export filters, native SQL, and asynchronous paths. Add MySQL A/B tests only for uncovered high-risk paths; do not duplicate existing outbound/replenishment scenarios.

## Lane C — Support grants

### Verified implementation evidence

- `PlatformSupportGrantService` governs request, separate approval/rejection and revocation; it requires current persisted platform permissions, active verified operators, tenant binding, independent approval, a maximum four-hour window and transactional audit writes.
- `PlatformSupportGrantAccessEvaluator` enforces exact operator, tenant, grant, approved state, time window, active tenant/operator, scope, recent MFA and current permission. It locks the authorization rows and writes an access audit inside the caller transaction.
- `PlatformSupportTenantMetadataReadService` is the only production consumer found. It exposes a deliberately limited tenant metadata projection.
- MySQL 8.4 consumer tests exercise grant/tenant mismatch, expiry/not-yet-started states, duplicate operation references/audit protection and a concurrent revoke/read lock boundary. Unit tests exercise missing/stale MFA, current permission revocation, missing grants, database failure and audit failure.

### Confirmed gap and remediation

The scope enum/schema list four scopes, while only `TENANT_METADATA_READ` has a production consumer. Before PR #411, grant requests could include the other three scopes, creating an approved grant that had no usable consumer. PR #411 restricts requests to `TENANT_METADATA_READ` and adds tests proving configuration, integration-diagnostics and tenant-audit-metadata scopes are rejected before JDBC access. Keep #411 unmerged until all required CI/security checks pass.

No support-grant HTTP controller exists. Do not expose support access to a frontend until the platform API boundary and route tests exist. Never add a generic tenant-data proxy.

## Lane D — Platform HTTP API

### Verified implementation evidence

- `PlatformSecurityConfiguration` registers an ordered, stateless security chain for `/api/platform/v1/**`, requires authentication, and uses a dedicated platform JWT decoder/converter.
- Platform principals are tenant-free; permission evaluation reads current persisted grants and denies on missing grants/data failures. HIGH/CRITICAL permissions require fresh MFA.
- Application services exist for platform operator role governance, tenant lifecycle and support-grant governance.
- Test-only `PlatformSecurityProbeController` exists for filter-chain testing; it is not a production API controller.

### Confirmed gap

The complete production source tree contains no `Controller.java` under `wms/platform` and no platform route mapping. The security chain is a protected namespace without the HTTP API surface needed by a platform UI. Do not treat application services as externally shipped endpoints.

### Next acceptance gate

Define the route inventory and DTO/error/idempotency contracts before implementation. Suggested first slices:
1. Read-only platform operator and tenant metadata, with exact read permissions and bounded pagination.
2. Support-grant request/approve/reject/revoke and metadata read, with recent MFA and audit behavior enforced in services.
3. Tenant lifecycle transitions, retaining action-specific permissions, confirmation, reason, idempotency and audit rollback.

Every endpoint needs positive/negative MockMvc tests for missing credentials, tenant JWT, wrong platform permission, inactive/stale operator, stale MFA, malformed IDs and audit failure. Service-level checks remain mandatory; never accept actor identity from request payloads.

## Integration rules

- Keep lanes on isolated branches. Do not edit the same Flyway migration or shared security configuration concurrently.
- Do not merge a lane based on docs or partial checks.
- Required checks: Backend CI, CodeQL, OSV scans and authenticated WMS API DAST.
- Keep MFA disabled and do not provision real Platform Owner/Tenant accounts during these implementation slices.
- Update the Master Roadmap only when the corresponding PR and evidence are verified.
