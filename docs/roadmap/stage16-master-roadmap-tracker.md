# Stage 16 — Master Roadmap & Completion Tracker

**Last updated:** 2026-11-29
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
| P0.1 Tenant MFA end-to-end | IN PROGRESS | V31/V32 persistence, TOTP cryptographic primitives, replay-protection port, and password reauthentication grant foundations exist. Enrollment orchestration, confirmation, recovery-code lifecycle, HTTP endpoints, step-up proof consumption, and privileged-service enforcement remain incomplete. MFA remains disabled by default. |
| P0.2 Tenant isolation verification | IN PROGRESS | Cross-tenant and nested-resource negative tests are being added incrementally, including packing package ownership coverage. Continue resource-by-resource review of child IDs, bulk/native queries, worker paths, and concurrency. |
| P0.3 Support grant enforcement | PARTIAL | Grant lifecycle, approval/revocation, evaluator, recent-MFA check, and one production tenant-metadata read consumer exist. Other scopes have no consumer. Complete expiry/not-yet-started/wrong-tenant/revocation-race and audit-failure integration coverage; no general support proxy or impersonation. |
| P0.4 Platform Administrator provisioning | PARTIAL | Platform Owner bootstrap singleton schema invariants have MySQL 8.4/Testcontainers coverage. No real operator/account has been provisioned. Enrollment delivery, one-time setup, password setup, MFA activation, activation/audit flow, and operational bootstrap runbook remain open. |
| P0.5 Platform HTTP API | NOT STARTED / PARTIAL FOUNDATION | Dedicated platform security chain, token-purpose validation, permission evaluator, and application services exist. Platform administration/support-grant HTTP controllers and route-to-service authorization tests remain open. |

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

These merges are scoped milestones only; they do not complete P0.2, P0.4, or the full Stage 16 audit.

## Parallel execution lanes

1. **Lane A — Tenant MFA (P0.1):** TOTP/enrollment/recovery orchestration, one-time grants, authenticated HTTP boundary, transactional step-up enforcement.
2. **Lane B — Tenant isolation (P0.2):** resource and nested-ID negative tests, bulk/native SQL review, async and concurrency audit.
3. **Lane C — Support grants (P0.3):** dedicated scope consumers, expiry/revocation race tests, audit atomicity and fail-closed verification.
4. **Lane D — Platform administration (P0.4/P0.5):** bootstrap provisioning lifecycle and explicit platform HTTP boundary, without creating real accounts or sending real email during development.
5. **Lane E — API maturity (P1):** compatible pagination rollout, response/error contract, OpenAPI, timezone/scheduling follow-through.

Parallel changes must use isolated branches and must not edit the same migration/version or shared security configuration concurrently. Integrate in dependency order and rerun the full Backend CI, CodeQL, dependency scan, and authenticated DAST at the appropriate gates.

## Change log

- 2026-11-29: Initial tracker created. Recorded merged PRs #394–#396 and current P0/P1 partial states from source/audit evidence.
- 2026-11-29: Recorded PR #398 merged for TOTP clock-skew boundaries. PR #397 adds support-grant expiry/start/tenant-binding checks; PR #400 adds tenant MFA reauthentication consume-binding checks. PR #399 itself remains under CI validation.
