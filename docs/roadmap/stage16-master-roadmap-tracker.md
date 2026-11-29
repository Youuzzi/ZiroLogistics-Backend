# Stage 16 — Master Roadmap & Completion Tracker

**Last updated:** 2026-11-30 (mainline and CI reconciliation)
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
| P0.1 Tenant MFA end-to-end | IN PROGRESS | V31/V32 persistence, TOTP cryptographic primitives, replay protection, password reauthentication grant foundations and factor lifecycle adapter exist. PR #413 merged opt-in runtime wiring; #433 merged keyed recovery-code storage/atomic one-time consumption (older PR #417 is a stale duplicate branch and is not the merge evidence); #418 merged purpose-, tenant-, membership- and credential-version-bound step-up proof persistence with MySQL concurrency tests. Enrollment/confirmation/revocation orchestration, recovery-code user flow, step-up orchestration, authenticated HTTP endpoints and privileged-service enforcement remain incomplete. MFA remains disabled by default. |
| P0.2 Tenant isolation verification | IN PROGRESS | PR #410 merged MySQL 8.4 A/B coverage for inventory master-data categories, items, identifiers, UOM conversions and lots; #414 records the inventory route-to-query trace; #421/#422 harden invitation acceptance identity/membership binding. #424 merged warehouse/location parent and cycle boundaries; #425 merged mixed-tenant manual-adjustment atomicity. PR #427 adds foreign-tenant serial identity rejection coverage for putaway; #435 adds mixed-tenant picking serial rejection coverage but its first Backend CI run exposed an incorrect test-only SQL join (unknown `picking_task_id` column). The assertion was corrected in commit `342f54e103014f79769e0dd906e5621007bae27e`; fresh CI is pending. PR #437 adds foreign-membership assignment rejection coverage for picking and packing; Backend CI is still running while CodeQL and DAST have passed. Continue remaining route families, HTTP boundaries, child-ID/bulk/native SQL review, workers and concurrency. |
| P0.3 Support grant enforcement | PARTIAL | Grant lifecycle, approval/revocation, evaluator, recent-MFA check, and one production tenant-metadata read consumer exist. PR #411 merged a restriction so only `TENANT_METADATA_READ` can be requested; other schema scopes remain unavailable without consumers. No general support proxy or impersonation. Continue consumer-level audit and failure-path coverage. |
| P0.4 Platform Administrator provisioning | PARTIAL | Platform Owner bootstrap singleton schema invariants have MySQL 8.4/Testcontainers coverage. No real operator/account has been provisioned. Enrollment delivery, one-time setup, password setup, MFA activation, activation/audit flow, and operational bootstrap runbook remain open. |
| P0.5 Platform HTTP API | IN PROGRESS / PARTIAL FOUNDATION | Dedicated platform security chain, token-purpose validation, permission evaluator and application services exist. #415 defines the v1 contract; #420 merged initial role-governance, tenant-lifecycle, support-grant command and scoped metadata-read endpoints; #426 merged safe conflict/malformed-request mapping and lifecycle idempotency MySQL coverage. PR #434 merged bounded operator/tenant inventory read endpoints with persisted permission checks, safe projections, MySQL/HTTP security tests (older PR #429 is a stale duplicate branch and is not the merge evidence); #428 adds remaining command-route controller coverage. Full endpoint-specific negative matrix, platform login/MFA/bootstrap and controlled first operator provisioning remain open. |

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
| #413 | MERGED | Opt-in tenant MFA factor lifecycle and replay adapter runtime wiring |
| #418 | MERGED | Tenant MFA step-up proof persistence and MySQL binding/concurrency tests |
| #419 | MERGED | Item master bounded pagination |
| #420 | MERGED | Initial Platform control-plane command endpoints and scoped support metadata read |
| #421 | MERGED | Invitation acceptance identity-binding regression tests |
| #422 | MERGED | Invitation acceptance service/principal tenant-membership binding |
| #424 | MERGED | Warehouse-scoped location parent and hierarchy-cycle isolation tests |
| #425 | MERGED | Mixed-tenant manual-adjustment allocation atomicity test |
| #426 | MERGED | Platform API conflict/malformed-request mapping and lifecycle idempotency tests |
| #433 | MERGED | Tenant MFA recovery-code persistence adapter and atomic one-time consumption |
| #434 | MERGED | Bounded read-only platform operator and tenant inventory APIs |
| #436 | MERGED | POS–WMS integration readiness architecture plan (documentation only) |
| #437 | MERGED | MySQL-backed cross-tenant picking/packing membership assignment isolation tests |
| #438 | MERGED | Central Platform architecture alignment, WMS source audit and product-adapter/roadmap documentation |

These merges are scoped milestones only; they do not complete P0.1–P0.5 or the full Stage 16 audit. PR #435 remains open pending completion of its fresh exact-head Backend CI rerun; CodeQL, both OSV checks, DAST and Analyze Java have passed on its current head.

## Parallel execution lanes

1. **Lane A — Tenant MFA (P0.1):** #413 runtime wiring, #433 recovery-code storage/consume, and #418 step-up proof persistence are merged behind opt-in configuration. Next implement enrollment/confirmation/revocation and proof orchestration, recovery-code user flow, authenticated HTTP boundary and transactional privileged-service enforcement.
2. **Lane B — Tenant isolation (P0.2):** #414 traces inventory master-data mappings; #424/#425 add warehouse hierarchy and mixed-tenant adjustment boundaries. #427 adds putaway serial identity isolation; #437 is merged with foreign-membership picking/packing assignment rejection tests; #435 adds mixed-tenant picking serial rejection and awaits fresh Backend CI on its corrected head. Continue route-to-query audit and uncovered nested/bulk/worker/concurrency tests.
3. **Lane C — Support grants (P0.3):** only metadata read is requestable after #411; next add any additional scope only alongside its permission mapping, dedicated consumer and MySQL/negative tests.
4. **Lane D — Platform administration (P0.4/P0.5):** #420 command endpoints and #426 error/idempotency handling are merged; #428 command-route coverage is merged; #434 bounded operator/tenant inventory reads are merged. #429 is a stale duplicate branch. Complete endpoint-specific negative HTTP tests, then platform login/MFA and guarded bootstrap. No real accounts or email are provisioned during development.
5. **Lane E — API maturity (P1):** compatible pagination rollout, response/error contract, OpenAPI, timezone/scheduling follow-through.

Parallel changes must use isolated branches and must not edit the same migration/version or shared security configuration concurrently. Integrate in dependency order and rerun the full Backend CI, CodeQL, dependency scan, and authenticated DAST at the appropriate gates.

## Change log

- 2026-11-29: Initial tracker created. Recorded merged PRs #394–#396 and current P0/P1 partial states from source/audit evidence.
- 2026-11-29: Recorded PR #398 merged for TOTP clock-skew boundaries. PR #397 adds support-grant expiry/start/tenant-binding checks; PR #400 adds tenant MFA reauthentication consume-binding checks. PR #399 itself remains under CI validation.
\n- 2026-11-29: Refreshed tracker after #410, #411 and #412 merged. Open parallel work: #413 tenant MFA adapter runtime wiring, #414 inventory master-data route-to-query trace, and #415 Platform HTTP API v1 contract. All remain subject to required CI/security checks; no P0 priority is marked complete.\n
- 2026-11-29: Verified merge refresh: #413, #418–#422 and #424–#426 are merged; #427, #428 and #429 are active CI work. Updated P0.1/P0.2/P0.5 evidence and remaining gaps. No P0 priority is marked complete.

- 2026-11-30: Mainline reconciliation after #433, #434 and #436 merged. Corrected recovery-code and platform inventory API merge references; recorded the POS–WMS architecture document as proposal-only. PR #435's earlier test-only assertion mismatch was corrected; its first rerun completed full regression/package successfully but Docker image build was cancelled, so a fresh exact-head Backend CI rerun is active. PR #437 passed all required checks and merged as `56f98bdf9e42a54e34561b4a418bcb51cdedee2a`; PR #438 Central Platform architecture/source-audit docs merged as `f7fed8fb25cd5a3e6a3cf35f2e4b10a747990bb7`. No P0 priority is marked complete.
- 2026-11-30: Updated this tracker after PR #437 merge. Picking/packing foreign-membership assignment coverage is now merged evidence; PR #435 remains pending fresh Backend CI. Central Platform architecture alignment and current WMS source-audit documents are merged through #438.
