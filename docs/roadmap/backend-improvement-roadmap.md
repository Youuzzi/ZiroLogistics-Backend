# Backend Improvement Roadmap

**Status (2026-12-05):** Prioritized backend security and operational backlog. Stage 16 P0 hardening remains active; real-account and privileged integration remain gated. Use the [Stage 16 master tracker](stage16-master-roadmap-tracker.md) and [current documentation reconciliation](../audits/backend-documentation-reconciliation-2026-12-05.md) as the live evidence sources.
**Source checkpoint reviewed for this roadmap refresh:** `02f3f73523d960c1cf781d82b9873140d627241c` (2026-12-05). Mainline includes #524, #525, #531, #532, #533, #534, #536, #537 and #544. PR #530 was closed without merge and is not mainline evidence.
**Rule:** Resume backend work based on security risk and frontend integration dependency, not to complete a checklist for its own sake.

## Priority 0 — Required before real account provisioning or privileged integration

### 1. Complete tenant MFA orchestration

**Current state:** Reauthentication grants, factor lifecycle persistence, enrollment start/confirmation, encrypted pending-factor storage, TOTP confirmation, and one-time recovery-code issuance foundations are merged (#524). Recovery-code storage/atomic consumption (#433), C1 step-up purpose/proof persistence (V36), and replay-safe primitives exist. MFA remains disabled by default.

**Remaining work:**
- End-to-end challenge and step-up proof orchestration.
- Atomic one-time proof consumption inside each protected privileged business transaction.
- Recovery-code redemption, replacement/revocation and user-facing recovery flow.
- Tenant MFA authenticated HTTP endpoints and full route/application integration.
- C1 action-time enforcement and MySQL concurrency/replay/rollback coverage across all protected actions.

**Acceptance:** No plaintext factor/recovery secrets persisted or logged; proofs are user/tenant/membership/credential-version/purpose-bound, short-lived, single-use, and transactionally consumed; platform MFA cannot satisfy tenant MFA.

### 2. Design and implement Platform Administrator provisioning

**Current state:** Platform operator persistence, separate JWT trust domain, authentication converter, permission evaluator, and governance services exist. No initial Platform Administrator is created by the current WMS tenant bootstrap command.

**Remaining work:**
- Define a separate, operator-only first-platform-admin provisioning process.
- Bind initial operator identity to secure email verification and MFA enrollment.
- Prevent public/self-service platform registration and prevent tenant bootstrap from silently creating platform privilege.
- Add command/audit/test evidence and a one-time completion marker or equivalent safe control.
- Verify actual deployed platform and tenant signing key material are distinct.

**Acceptance:** A clean database can be provisioned through a controlled, audited, one-time process without default credentials or public bootstrap endpoints; repeat/concurrent attempts fail closed.

### 3. Enforce support-grant access boundaries

**Current state:** Support-grant governance supports requests, approvals, rejection, revocation, constrained scopes, distinct approver, active-tenant checks, bounded grant duration, and audit events. `TENANT_METADATA_READ` is the only verified production consumer; other scopes remain unavailable without dedicated consumers and authorization tests.

**Remaining work:**
- Define a separate support principal/access context; do not impersonate a tenant user.
- Enforce tenant, purpose, scope allowlist, start/expiry, revocation, and tenant lifecycle state on every access.
- Keep support scopes read-only and limited to approved metadata/configuration/diagnostic/audit metadata.
- Add an explicit, narrowly scoped HTTP/service boundary and audit every access.
- Add MySQL tests for not-yet-active, expired, revoked, suspended-tenant, scope mismatch, approval/revocation races, and audit rollback.

**Acceptance:** An approved grant alone never bypasses tenant authorization; no unrestricted impersonation or transaction/posting access exists.

## Priority 1 — Complete tenant isolation and workflow evidence

### 4. Route-to-query verification

Map every HTTP route and non-HTTP entry point to principal resolution, permission checks, service methods, SQL predicates, and tenant-owned records.

Prioritize:
- Foreign-tenant nested and bulk public IDs.
- Detail/list/search/count/pagination query consistency.
- Not-found versus forbidden behavior and existence disclosure.
- Tenant equality in joins and parent-child ownership.
- Direct service invocation, workers, command runners, and scheduled tasks.

### 5. MySQL integration tests for operational workflows

Add focused MySQL 8.4 Testcontainers tests for:
- Shipping, picking, packing nested identifiers and state transitions.
- Concurrent picking confirmation, package sealing/completion, and shipment shipping.
- Inventory reservation/posting delegation and mismatched tenant/principal inputs.
- Audit event failure rolling back the business mutation.
- Cross-tenant negative cases for bulk IDs and parent-child relationships.

Do not replace stronger MySQL integration tests with mocks or reduce existing regression coverage to make CI green.

### 6. Platform authorization and HTTP boundary

Complete the platform route surface only after the operator permission model and service boundary are stable. Add negative tests for missing permission, stale operator state, invalid MFA freshness, tenant/platform token confusion, and persistence failure. Ensure platform principal authorities are not implicitly trusted.

## Priority 2 — Quality and operational maturity

### 7. Coverage and test evidence

- Capture reproducible JaCoCo reports on the current baseline.
- Map critical business/security risks to tests.
- Set package-level thresholds only after reviewing a stable baseline.
- Preserve evidence labels: runtime verified, MySQL integration verified, source reviewed, partially verified, and unverified.

### 8. Performance and reliability

- Extend beyond read-only baseline scenarios to representative receiving, posting, picking, and shipping workloads.
- Measure latency, throughput, error rate, DB contention, and resource use.
- Define SLOs and capacity targets before setting CI thresholds.

### 9. Production infrastructure and operations

Deferred until the product and integration flows stabilize:
- Secret management and key rotation.
- TLS/reverse proxy and trusted-proxy configuration.
- Monitoring, alerting, structured audit retention.
- Backup/restore and disaster-recovery drills.
- Deployment pipeline, migration release policy, rollback strategy.
- SaaS entitlements, billing, and payment provider selection.

## Frontend integration sequence — gated on documentation completion

PR #367 and PR #368 are merged. After accepting this handoff, frontend foundation may proceed with synthetic data behind replaceable repository/service interfaces. Do not connect real accounts or privileged production-like flows until the following gates are met:
1. Confirm the documentation handoff and API compatibility boundaries.
2. Complete Platform Administrator provisioning design.
3. Complete required tenant MFA orchestration.
4. Verify tenant context and permission enforcement for the API flows being integrated.
5. Provision a dedicated development tenant and Tenant Owner through the controlled bootstrap process.
6. Replace mock repositories with API adapters and run end-to-end tests.

---
Backlog items are not claims of implementation. Re-scope each item against the current source and tests when resumed.
