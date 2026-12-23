# Stage 16 — Master Roadmap & Completion Tracker

**Last updated:** 2026-12-06 (Spring Framework remediation checkpoint; PR #545/#546/#547 evidence retained)
**Purpose:** Single operational index for Stage 16 backend hardening. This tracker separates verified implementation evidence from planned work. A merged PR is not, by itself, proof that a priority is complete. Use the [2026-12-05 source/test audit](../audits/backend-source-test-audit-2026-12-05.md), [master gap register](../audits/master-backend-gap-register-2026-12-05.md) and [documentation reconciliation](../audits/backend-documentation-reconciliation-2026-12-05.md) as the current evidence set.

## Cross-cutting security dependency checkpoint — 2026-12-06

The Spring Framework findings CVE-2026-47884, CVE-2026-47890 and CVE-2026-59281 were remediated by upgrading the managed platform to Spring Boot 4.2.0 / Spring Framework 7.1.0 / Spring Security 7.2.0 on Java 21. This closes the dependency findings only; it does not close Stage 16 tenant MFA enforcement, tenant-isolation verification, support-grant consumers, API contract, or workflow lifecycle items. Full Maven verification passed after the proof-expiry regression fix (826 tests, 305 skipped due to unavailable local Docker). See [remediation evidence](../security/spring-framework-upgrade-2026-12-06.md) and [audit progress](../audits/backend-full-audit-2026-12-06.md).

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
| P0.1 Tenant MFA end-to-end | IN PROGRESS | V31/V32 persistence, TOTP cryptographic primitives, replay protection, password reauthentication grant foundations and factor lifecycle adapter exist. #413 merged opt-in runtime wiring; #433 merged keyed recovery-code storage/atomic one-time consumption; #418 merged purpose-, tenant-, membership- and credential-version-bound step-up proof persistence with MySQL concurrency tests. Factor lifecycle, reauthentication and recovery-code persistence adapters are present, and the step-up proof MySQL adapter enforces identity/purpose/transaction binding. No production step-up proof orchestrator/caller or tenant MFA HTTP controller was found. Enrollment/confirmation/revocation orchestration, recovery-code user flow, step-up orchestration, authenticated HTTP endpoints and privileged-service enforcement remain incomplete. See the [2026-11-30 MFA/platform support source audit](../audits/stage16-mfa-support-platform-audit-2026-11-30.md). MFA remains disabled by default. |
| P0.2 Tenant isolation verification | IN PROGRESS | Tenant-scoped membership resolution, composite tenant relationships and MySQL A/B coverage exist across major inventory/workflow paths. PR #536 merged authenticated C1 HTTP boundary evidence for picking, putaway, shipping and adjustment; PR #537 merged MySQL A/B isolation for inventory position and all seven reporting status aggregates. PR #546 adds replenishment assigned-membership enforcement; PR #547 adds putaway wrong-assignee MySQL negative-path evidence. PR #530 was closed without merge and is not mainline evidence. Remaining: full effective runtime route → service → query → persistence matrix, uncovered parent/child and bulk-ID paths, and async worker/command-runner tenant identity. Do not infer that all 145 source mapping annotations have route-wide tenant proof. See the route-to-query verification plan and 2026-12-05 source/test audit. |
| P0.3 Support grant enforcement | PARTIAL | Grant lifecycle, approval/revocation, evaluator, recent-MFA check, and one production tenant-metadata read consumer exist. PR #411 merged a restriction so only `TENANT_METADATA_READ` can be requested; other schema scopes remain unavailable without consumers. No general support proxy or impersonation. Continue consumer-level audit and failure-path coverage. |
| P0.4 Platform Administrator provisioning | PARTIAL | V34 bootstrap-state schema, bootstrap-token cryptography, platform credential-authentication, login-throttle adapter, JWT, TOTP verifier and MFA secret encryption foundations exist. No complete production owner enrollment/login/MFA flow, V34 state consumer or secure delivery flow was found. This repository audit did not verify that a real first Platform Owner has been provisioned. Tenant provisioning remains a guarded command-runner/service path; no platform tenant-create route. Keep platform auth disabled until end-to-end provisioning and recovery are complete. |
| P0.5 Platform HTTP API | IN PROGRESS / PARTIAL FOUNDATION | The controller exposes 12 route methods for operator/tenant reads, role assignment/revocation, tenant lifecycle, support-grant decisions and one scoped metadata read. Separate platform security chain, persisted permission evaluator and recent-MFA checks exist. No platform login/operator provisioning/tenant-create route exists. Complete endpoint-specific persisted-permission denial matrix and bootstrap/login/MFA integration. |

### P0 acceptance gates

- **P0.1:** tenant MFA is fully enrolled and confirmed; replay-safe TOTP and one-time recovery codes work; proof is purpose/tenant/membership/credential-version bound and consumed transactionally; platform MFA cannot satisfy tenant MFA; key management and operational runbooks are reviewed.
- **P0.2:** every protected resource and child identifier is tenant-scoped; negative tests prove cross-tenant reads/writes/bulk operations fail without side effects; async and concurrency paths are reviewed.
- **P0.3:** each exposed scope maps to an explicit current platform permission and dedicated read-only consumer; every access checks exact tenant/operator/grant/scope/time/MFA and writes transactional audit; revocation/expiry races fail closed.
- **P0.4:** first Platform Administrator bootstrap is single-use, time-bounded, securely delivered, auditable, MFA-enforced, and does not expose credentials or bypass normal authorization. No automatic account creation or default password.
- **P0.5:** platform routes are explicitly registered, protected by the platform chain, deny tenant principals, enforce current persisted permissions in services, and have positive/negative HTTP plus MySQL integration coverage.

## Priority 1 — API maturity

| Work package | Current status | Verified baseline / remaining work |
|---|---|---|
| P1.1 API response consistency | IN PROGRESS | WMS uses a stable `code/message` error envelope; platform uses a distinct correlation-ID envelope. Success shapes still mix raw arrays, maps and paged responses. PR #548 adds explicit WMS 405 mapping and regression coverage. PR #549 prioritizes platform-specific advice over the broad WMS fallback and adds combined-advice MockMvc coverage; full Spring Boot dual-security-chain integration remains open. A complete versioned success/error contract is still required. |
| P1.2 Pagination and collection limits | PARTIAL | Selected warehouse/location, item master-data, inventory, transfer, role and platform reads support bounded page/size. Many workflow list endpoints remain bare arrays with fixed `LIMIT 200` or `LIMIT 500`; these are bounded but not consistently client-paginated. Audit each endpoint and preserve legacy compatibility. |
| P1.3 Error handling | PARTIAL | Representative WMS error contracts and platform safe fallback exist. PR #552 adds explicit `HttpRequestMethodNotSupportedException` → 405 mapping and an authenticated route-level WMS MVC/security-chain test for the stable envelope; PR #548 was superseded after its standalone test-harness assertion failed. PR #549 prioritizes the platform-specific correlation-ID advice over the broad WMS fallback with combined-advice MockMvc coverage. Full Spring Boot dual-security-chain integration remains unverified; do not mark this package complete. |
| P1.4 OpenAPI | NOT STARTED | No runtime OpenAPI generator dependency was found; the DAST OpenAPI YAML is a scan input, not the complete contract for all 21 controllers. Generate/review OpenAPI after response and error conventions stabilize. |
| P1.5 Timezone and scheduling | PARTIAL | Tenant IANA timezone validation and tenant-local business-date logic use an injected UTC clock. Schedule fields remain timezone-free `LocalDateTime` with unresolved tenant-local/DST/wire semantics. Replenishment planning is API-invoked, not scheduled; email outbox is the only production `@Scheduled` worker found. |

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
| #443 | MERGED | Stage 16 MFA and platform support source audit; reconciled P0.1/P0.3/P0.4 evidence |
| #445 | MERGED | Tenant-A cannot discover tenant-B barcode, nested lots or UOM conversions |
| #446 | MERGED | Platform API safe generic error fallback and explicit MVC status mappings |
| #448 | MERGED | Mixed-tenant serial IDs rejected during picking confirmation without side effects |
| #450 | MERGED | Refreshed P0.2 tenant-isolation route-to-query verification plan and current route inventory limitations |
| #452 | MERGED | Platform command HTTP boundary rejects tenant-audience tokens without invoking command services |
| #453 | MERGED | Central Platform documentation reconciled to current WMS source and cross-product readiness boundaries |
| #536 | MERGED | Authenticated C1 HTTP boundary evidence for picking, putaway, shipping and adjustment commands; merged master gap register |
| #537 | MERGED | MySQL A/B tenant isolation for inventory position and all seven operational reporting status aggregates |
| #539 | MERGED | Email outbox no longer schedules an immediate retry after SMTP acceptance if SENT persistence fails; stale-lease recovery remains at-least-once |
| #544 | MERGED | Argon2 benchmark/concurrency tests tagged adversarial; Backend CI timeout increased from 25 to 60 minutes |
| #546 | MERGED | Replenishment task start/confirm enforce assigned-membership ownership; MySQL wrong-assignee regression test |
| #547 | MERGED | Putaway MySQL wrong-assignee start/confirm denial and no-side-effect regression test |
| #438 | MERGED | Central Platform architecture alignment, WMS source audit and product-adapter/roadmap documentation |
| #439 | MERGED | Stage 16 master tracker reconciliation after #437 and #438 |

These merged changes are scoped milestones only; they do not complete P0.1–P0.5 or the full Stage 16 audit. This tracker records merged-main evidence only.

## Parallel execution lanes

1. **Lane A — Tenant MFA (P0.1):** #413 runtime wiring, #433 recovery-code storage/consume, and #418 step-up proof persistence are merged behind opt-in configuration. Next implement enrollment/confirmation/revocation and proof orchestration, recovery-code user flow, authenticated HTTP boundary and transactional privileged-service enforcement.
2. **Lane B — Tenant isolation (P0.2):** #414 traces inventory master-data mappings; #424/#425 add warehouse hierarchy and mixed-tenant adjustment boundaries. #427 adds putaway serial identity isolation; #437 adds foreign-membership picking/packing assignment rejection tests; #445 adds foreign-tenant barcode lookup and nested item lot/UOM-conversion read rejection; #448 adds mixed-tenant serial rejection on picking confirmation with no side effects; #450 refreshes the verification plan and route inventory caveats. Continue remaining inventory route/query mappings and runtime mapping registry, shipment/stock-count/packing/transfer/replenishment parent-child and bulk IDs, MySQL A/B reporting coverage, and async worker tenant identity. #463 adds focused inventory HTTP routing evidence; #464 adds invitation acceptance HTTP/security-chain evidence; #465 adds inactive membership/global-user MySQL rejection tests; #470/#472/#474 add same-tenant stock-count, outbound-shipment and transfer parent-child substitution tests; #475 adds replenishment task-line parent scoping; #476 verifies inventory-adjustment allocation composite-FK integrity. All these PRs are merged after required CI/security checks. Remaining: full inventory route-to-query and HTTP/query/concurrency matrix; packing-specific same-tenant parent-child/bulk paths; additional shipment allocation transitions; MySQL A/B for every reporting filter/query shape; async worker and command-runner tenant identity. P0.2 remains partial; service-level and focused HTTP evidence are not route-wide certification.
3. **Lane C — Support grants (P0.3):** only metadata read is requestable after #411; next add any additional scope only alongside its permission mapping, dedicated consumer and MySQL/negative tests.
4. **Lane D — Platform administration (P0.4/P0.5):** #420 command endpoints and #426 error/idempotency handling are merged; #428 command-route coverage is merged; #434 bounded operator/tenant inventory reads and #452 tenant-token command-route rejection tests are merged. Complete persisted-permission negative HTTP matrix, then platform login/MFA and guarded bootstrap. No real accounts or email are provisioned during development.
5. **Lane E — API maturity (P1):** compatible pagination rollout, response/error contract, OpenAPI, timezone/scheduling follow-through.

Parallel changes must use isolated branches and must not edit the same migration/version or shared security configuration concurrently. Integrate in dependency order and rerun the full Backend CI, CodeQL, dependency scan, and authenticated DAST at the appropriate gates.

## Change log

- 2026-11-29: Initial tracker created. Recorded merged PRs #394–#396 and current P0/P1 partial states from source/audit evidence.
- 2026-11-29: Recorded PR #398 merged for TOTP clock-skew boundaries. PR #397 adds support-grant expiry/start/tenant-binding checks; PR #400 adds tenant MFA reauthentication consume-binding checks. PR #399 itself remains under CI validation.
\n- 2026-11-29: Refreshed tracker after #410, #411 and #412 merged. Open parallel work: #413 tenant MFA adapter runtime wiring, #414 inventory master-data route-to-query trace, and #415 Platform HTTP API v1 contract. All remain subject to required CI/security checks; no P0 priority is marked complete.\n
- 2026-11-29: Verified merge refresh: #413, #418–#422 and #424–#426 are merged; #427, #428 and #429 are active CI work. Updated P0.1/P0.2/P0.5 evidence and remaining gaps. No P0 priority is marked complete.

- 2026-11-30: Added PR #442 evidence for mixed-tenant serial rejection during picking confirmation; the P0.2 work package remains IN PROGRESS.
- 2026-11-30: Mainline reconciliation after #433, #434, #436, #437 and #438 merged. Corrected recovery-code and platform inventory API merge references; recorded the POS–WMS architecture document as proposal-only; recorded #437's MySQL-backed picking/packing membership-assignment isolation coverage; and merged the Central Platform architecture/source-audit documentation. No P0 priority is marked complete.
- 2026-11-30: Updated this tracker after #437 and #438 merged. Picking/packing foreign-membership assignment coverage is now merged evidence; Central Platform architecture alignment and current WMS source-audit documents are in main. #439 reconciles this tracker after those merges; no P0 priority is marked complete.
- 2026-11-30: Recorded #443 MFA/support/platform bootstrap audit, #445 nested inventory-master read isolation, #446 platform API safe error fallback, and #448 mixed-tenant picking serial rejection. P0.1–P0.5 remain incomplete; P0.2 remains IN PROGRESS and P1.3 remains PARTIAL.

- 2026-11-30: Refreshed after #450, #452 and #453 merged. #450 clarifies P0.2 route inventory limitations and outstanding route-to-query/HTTP gaps; #452 verifies tenant-audience tokens cannot invoke three privileged platform command services; #453 reconciles Central Platform documentation on current main. P0.2 and P0.5 remain IN PROGRESS; no P0 priority is complete.

- 2026-11-30: Merged #458, #460 and #461 after Backend CI, CodeQL and authenticated WMS API DAST all passed. Added narrowly scoped MySQL 8.4 evidence for foreign-tenant serial rejection in replenishment confirmation, stock-count observation and transfer allocation dispatch. Updated P0.2 remaining gaps conservatively; no P0 priority is complete.

- 2026-11-30: Reconciled #462–#465. #462 merged documentation reconciliation for #458/#460/#461; #464 adds invitation acceptance HTTP/security-chain coverage; #465 adds MySQL rejection for suspended/removed memberships and suspended global users. #463's authenticated inventory HTTP route tests passed Backend CI, CodeQL and authenticated DAST after the cancelled Backend CI job was rerun, then merged. This is focused HTTP-boundary evidence only; P0.2 remains IN PROGRESS. No P0 priority is marked complete.

- 2026-11-30: #463 merged after the rerun of its cancelled Backend CI job passed, alongside CodeQL and authenticated WMS API DAST. Recorded static inventory lookup routing and nested item-lot principal/parent-ID forwarding as focused HTTP evidence; the remaining 19 declared inventory mappings and full runtime route registry are still open. P0.2 remains IN PROGRESS.

- 2026-11-30: Added a focused verification task for same-tenant stock-count parent/child substitution: a line from one count must not be recordable against another count owned by the same tenant. Pending MySQL CI evidence; this does not close other parent-child or bulk-ID paths. P0.2 remains IN PROGRESS.


- 2026-11-30: #467 merged after Backend CI, CodeQL, OSV and authenticated DAST passed. Added MySQL 8.4 A/B evidence for the seven operational reporting workflow status aggregates (inbound receipts, putaway tasks, outbound shipments, transfers, replenishment tasks, stock counts and inventory adjustments). This does not certify every report filter or query shape.
- 2026-11-30: #469 merged after Backend CI, CodeQL, OSV and authenticated DAST passed. The effective Spring MVC registry test confirms all 21 inventory master-data mappings are registered and the static item lookup mapping is present. This is route-registration evidence, not full route-to-query certification.
- 2026-11-30: #470 and #472 are pending CI for same-tenant parent/child substitution tests: stock-count line under wrong count and outbound shipment line under wrong shipment. #471 records the coverage plan. P0.2 remains IN PROGRESS.

- 2026-11-30: #470, #472 and #474 merged with Backend CI, CodeQL, OSV and authenticated DAST green. Recorded same-tenant stock-count line/count, outbound shipment line/shipment and transfer allocation/transfer parent-child substitution evidence.
- 2026-11-30: #475 and #476 merged after Backend CI, CodeQL Security Analysis and authenticated WMS API DAST all passed. #475 verifies replenishment task-line parent scoping and no side effects when a line number exists only under another same-tenant task; #476 verifies MySQL composite-FK protection against reparenting an adjustment allocation to another same-tenant adjustment line. P0.2 remains IN PROGRESS; packing-specific and broader route-to-query/worker gaps remain open.
- 2026-12-03: #533 merged direct inventory posting and outbound allocation authenticated HTTP boundary evidence (principal/command forwarding and 403 mapping); #532 merged authenticated operational-summary permission-denial HTTP evidence. #530 adds the remaining picking/putaway/shipping-commit/adjustment C1 HTTP cases and remains open pending Backend CI, CodeQL, OSV and authenticated DAST. These are narrow adapter-verification slices, not completion of CAP-002 or CAP-008.


- 2026-12-05: Reconciled current main at `02f3f735`. PR #536 merged authenticated C1 HTTP boundary coverage; #537 merged reporting MySQL A/B isolation; #544 merged Argon2 adversarial tags and a 60-minute CI timeout. PR #530 is closed without merge. P0.1–P0.5 remain incomplete; P0.2 remains IN PROGRESS.
