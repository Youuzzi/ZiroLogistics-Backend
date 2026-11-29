# Stage 16 — Master Roadmap & Completion Tracker

**Last updated:** 2026-11-29 (parallel lane refresh)
**Purpose:** Single operational index for Stage 16 backend hardening. This tracker separates verified implementation evidence from planned work. A merged PR is not, by itself, proof that a priority is complete.

## Status rules

- **NOT STARTED** — no implementation work has been verified.
- **IN PROGRESS** — implementation or audit is active; acceptance criteria remain open.
- **PR / CI** — a scoped change is under review or its required checks are running.
- **PARTIAL** — a narrow slice is implemented, but the priority acceptance criteria are not complete.
- **COMPLETE** — all documented acceptance criteria, negative tests, integration evidence, and required security checks have passed.

Never mark a security priority complete from documentation alone. Record the exact PR, commit, test evidence, and remaining gaps.

## Priority 0 — Security hardening

| Work package | Current status | Verified baseline / remaining work |
|---|---|---|
| P0.1 Tenant MFA end-to-end | IN PROGRESS | V31/V32 persistence, TOTP cryptographic primitives, replay protection, password reauthentication grant foundations, and factor lifecycle adapter exist. PR #413 wires the factor lifecycle and replay adapters into the opt-in WMS runtime and adds composition tests (CI pending). Enrollment orchestration, recovery-code persistence/consumption, step-up proof lifecycle, HTTP endpoints, and privileged-service enforcement remain incomplete. MFA remains disabled by default. |
| P0.2 Tenant isolation verification | IN PROGRESS | PR #410 merged MySQL 8.4 A/B regression coverage for inventory master-data categories, items, identifiers, UOM conversions and lots. PR #414 records a focused 21-mapping source trace and corrects the earlier stale controller count. Continue HTTP-level route verification, remaining child-ID/bulk/native SQL review, workers and concurrency. |
| P0.3 Support grant enforcement | PARTIAL | Grant lifecycle, approval/revocation, evaluator, recent-MFA check, and one production tenant-metadata read consumer exist. PR #411 merged a restriction so only `TENANT_METADATA_READ` can be requested; other schema scopes remain unavailable without consumers. No general support proxy or impersonation. Continue consumer-level audit and failure-path coverage. |
| P0.4 Platform Administrator provisioning | PARTIAL | Platform Owner bootstrap singleton schema invariants have MySQL 8.4/Testcontainers coverage. No real operator/account has been provisioned. Enrollment delivery, one-time setup, password setup, MFA activation, activation/audit flow, and operational bootstrap runbook remain open. |
| P0.5 Platform HTTP API | IN PROGRESS / PARTIAL FOUNDATION | Dedicated platform security chain, token-purpose validation, permission evaluator, and application services exist. PR #415 defines the proposed v1 route/permission/DTO/error contract (CI pending); no production platform controllers or endpoint-level HTTP tests exist yet. |

### P0 acceptance gates

- **P0.1:** tenant MFA is fully enrolled and confirmed; replay-safe TOTP and one-time recovery codes work; proof is purpose/tenant/membership/credential-version bound and consumed transactionally; platform MFA cannot satisfy tenant MFA; key management and operational runbooks are reviewed.
- **P0.2:** every protected resource and child identifier is tenant-scoped; negative tests prove cross-tenant reads/writes/bulk operations fail without side effects; async and concurrency paths are reviewed.
- **P0.3:** each exposed scope maps to an explicit current platform permission and dedicated read-only consumer; every access checks exact tenant/operator/grant/scope/time/MFA and writes transactional audit; revocation/expiry races fail closed.
- **P0.4:** first Platform Administrator bootstrap is single-use, time-bounded, securely delivered, auditable, MFA-enforced, and does not expose credentials or bypass normal authorization. No automatic account creation or default password.
- **P0.5:** platform routes are explicitly registered, protected by the platform chain, deny tenant principals, enforce current persisted permissions in services, and have positive/negative HTTP plus MySQL integration coverage.

## Priority 1 — API maturity

| Work package | Current status | Verified baseline / remaining work |
|---|---|---|
| P1.1 API response consistency | IN PROGRESS | Preserve established response contracts while introducing consistent envelopes in opt-in/versioned paths. Audit remaining endpoints and error responses. |
| P1.2 Pagination and collection limits | PARTIAL | Warehouse/location collection endpoints support opt-in pagination while requests without pagination parameters retain the legacy bare-array response. Extend safely to other collection endpoints with bounded limits. |
| P1.3 Error handling | NOT STARTED / PARTIAL FOUNDATION | Inventory exception mappings and standardize safe error codes without leaking internals. |
| P1.4 OpenAPI | NOT STARTED | Generate and review API contract after response and error conventions stabilize. |
| P1.5 Timezone and scheduling | PARTIAL | UTC persistence/session conventions and tenant-local replenishment date handling have landed. Continue worker scheduling, DST, and tenant-local boundary verification. |

## Merged evidence recorded

| PR | Result | Scope |
|---|---|---|
| #395 | MERGED | Warehouse/location opt-in pagination with legacy bare-array compatibility |
| #396 | MERGED | Packing nested-resource cross-tenant regression test |
| #394 | MERGED | MySQL 8.4/Testcontainers Platform Owner bootstrap-state invariant tests |
| #398 | MERGED | Tenant TOTP rejects codes outside the allowed one-step clock-skew window |
| #410 | MERGED | Inventory master-data MySQL A/B tenant-boundary regression tests |
| #411 | MERGED | Restrict support grants to the only implemented production read scope |
| #412 | MERGED | Stage 16 parallel-lane audit evidence snapshot |

These merges are scoped milestones only; they do not complete P0.2, P0.4, or the full Stage 16 audit.

## Parallel execution lanes

1. **Lane A — Tenant MFA (P0.1):** #413 registers factor lifecycle/replay persistence adapters behind opt-in config; next implement enrollment orchestration, recovery-code storage/consumption, step-up proof lifecycle, authenticated HTTP boundary and transactional enforcement.
2. **Lane B — Tenant isolation (P0.2):** #414 traces inventory master-data controller mappings to tenant-scoped service queries; next add runtime mapping/HTTP boundary and concurrency tests, then continue other route families.
3. **Lane C — Support grants (P0.3):** only metadata read is requestable after #411; next add any additional scope only alongside its permission mapping, dedicated consumer and MySQL/negative tests.
4. **Lane D — Platform administration (P0.4/P0.5):** #415 defines the proposed platform HTTP API contract; next implement read-only endpoints, then guarded governance endpoints. Bootstrap provisioning remains separate; no real accounts or email during development.
5. **Lane E — API maturity (P1):** compatible pagination rollout, response/error contract, OpenAPI, timezone/scheduling follow-through.

Parallel changes must use isolated branches and must not edit the same migration/version or shared security configuration concurrently. Integrate in dependency order and rerun the full Backend CI, CodeQL, dependency scan, and authenticated DAST at the appropriate gates.

## Change log

- 2026-11-29: Initial tracker created. Recorded merged PRs #394–#396 and current P0/P1 partial states from source/audit evidence.
- 2026-11-29: Recorded PR #398 merged for TOTP clock-skew boundaries. PR #397 adds support-grant expiry/start/tenant-binding checks; PR #400 adds tenant MFA reauthentication consume-binding checks. PR #399 itself remains under CI validation.
\n- 2026-11-29: Refreshed tracker after #410, #411 and #412 merged. Open parallel work: #413 tenant MFA adapter runtime wiring, #414 inventory master-data route-to-query trace, and #415 Platform HTTP API v1 contract. All remain subject to required CI/security checks; no P0 priority is marked complete.\n