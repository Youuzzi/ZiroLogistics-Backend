# WMS Backend Master Gap Register — 2026-12-05

**Baseline:** `main` at commit `02f3f73523d960c1cf781d82b9873140d627241c` after PR #544.
**Last reconciled:** 2026-12-05 (post-baseline execution update)
**Supersedes:** [2026-12-04 register](master-backend-gap-register-2026-12-04.md), retained as a historical checkpoint.
**Scope:** CAP-001 through CAP-012. This register consolidates known implementation gaps, verification gaps, and product/security decision gates. It is not a claim that every possible workflow has been exhaustively audited.

## 1. How to read this register

A row is a **tracked work item**, not necessarily a missing feature or a separate code defect. Do not add the rows together and call the result “bugs”.

- **Confirmed gap:** current source or a bounded source audit shows a missing capability/control.
- **Verification gap:** implementation exists, but the required route/query/tenant/concurrency/operational evidence is incomplete.
- **Decision gate:** behavior depends on an unapproved business, security, or product rule. Do not guess and implement it.
- **Separate program:** valid product work, but not a prerequisite for WMS core integrity unless explicitly brought into scope.

Priority meanings:
- **P0:** security, tenant isolation, or inventory integrity; must close before production readiness.
- **P1:** workflow/API/operations maturity; close before declaring the relevant capability production-ready.
- **P2:** later product capability or a separately governed platform program.

Closure rule: a work item is closed only after the implementation or decision is recorded, relevant tests pass, docs are updated, and the change is merged to `main`. An open PR or a passing mocked-service HTTP test is not proof of persisted authorization, tenant SQL isolation, or workflow integrity.


## 1.1 Post-baseline execution update (2026-12-05)

The source audit baseline remains `02f3f73523d960c1cf781d82b9873140d627241c`; subsequent merged source/test changes are recorded without rewriting the historical baseline. PR #546 closes CAP007-F04 (replenishment assignee enforcement), and PR #547 closes CAP005-F04 (putaway wrong-assignee negative-path evidence). PR #548 is in progress for the WMS 405 error contract; it does not close the dual-security-chain advice integration finding. The repository-wide 231-production/170-test file-by-file audit remains incomplete.

## 1.2 C1 reservation permission matrix update (2026-12-05)

PR #551 adds the missing custom-role negative case for picking confirmation: `WMS_INVENTORY_RESERVE` remains granted while `WMS_PICKING_CONFIRM` is revoked. The test asserts denial and unchanged reservation/on-hand balances, ledger count, picked quantity, task status and confirmation rows. Existing tests already cover outbound allocation with each of its two permissions independently absent, and picking confirmation with reserve absent. This is intended to complete the permission-present/absent boundary matrix for the reviewed allocation/confirmation paths; mark CAP002-F05 closed only after required MySQL CI passes and the PR is merged.

## 2. Master register

### CAP-001 — Capability governance

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP001-F01 | Governance | P0 | IN PROGRESS | There was no single consolidated CAP-001–012 register with consistent finding IDs, evidence boundaries, decision gates, and merge-based closure rules. This document establishes the baseline; keep it reconciled after every material merge and fresh audit. |

### CAP-002 — Identity, RBAC, tenant isolation and security

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP002-F01 | Confirmed security gap | P0 | OPEN | C1 permissions declare fresh MFA, but the traced high-risk action services do not yet consume a trusted, purpose-bound, fresh-MFA proof inside the protected transaction. Complete challenge/factor verification, replay-safe proof issuance/consumption, authenticated HTTP flow, and fail-closed enforcement. Tenant MFA remains opt-in and disabled by default. |
| CAP002-F02 | Verification gap | P0 | IN PROGRESS | Tenant isolation has substantial MySQL and focused HTTP coverage. PR #537 proves A/B isolation for the inventory-position query and all seven current workflow status aggregates. PR #536 merged authenticated C1 HTTP boundary evidence for picking, putaway, shipping and adjustment commands; PR #530 was closed without merge and is not mainline evidence. The complete effective runtime route → service → query → persistence matrix remains uncertified; uncovered parent/child and bulk-ID paths, shipment allocation transitions, and any additional query shapes still require cross-tenant negative tests and no-side-effect assertions. |
| CAP002-F03 | Verification gap | P0 | OPEN | Tenant identity propagation through asynchronous execution and any command runner is not fully established. Inventory every async entry point and prove tenant, actor, authorization and audit context are propagated or deliberately unavailable. |
| CAP002-F04 | Product/authorization decision | P1 | DECISION REQUIRED | Single-operator UMKM workflows and custom-role delegation can block a sole Tenant Owner from assigning certain operational capabilities. Decide the safe self-assignment/delegation model without weakening Owner boundaries or SoD. |
| CAP002-F05 | Verification gap | P1 | IN PROGRESS | Outbound allocation and picking confirmation rely on the additional `WMS_INVENTORY_RESERVE` permission. `WmsOutboundShipmentMySqlIntegrationTest` already proves outbound allocation fails when either `WMS_INVENTORY_RESERVE` or `WMS_OUTBOUND_SHIPMENT_ALLOCATE` is independently revoked, and picking confirmation fails when reserve is revoked. PR #551 adds the missing inverse picking case: reserve remains granted while `WMS_PICKING_CONFIRM` is revoked, proving denial and no stock/ledger/audit/task/confirmation side effects. The fixture creates a tenant-custom role with explicit permissions. Close after the MySQL CI test passes and merges; keep the dependency explicit in the permission contract. |
| CAP002-F06 | Security policy gate | P0 | GUARDRAIL ACTIVE | Direct `WMS_INVENTORY_POST` remains excluded from assignable role templates. Preserve that restriction until every allowed movement is threat-modelled and a safe workflow-bound posting contract is approved. C1 SoD disposition also needs an explicit action-by-action threat-model decision. |

### CAP-003 — Warehouse and master data

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP003-F01 | Confirmed capability gap + decision | P1 | OPEN | Supplier/customer/carrier business-partner tables exist and workflows consume them, but the inspected production source has no partner CRUD application service/controller. Decide whether WMS owns this lifecycle or consumes an external master-data contract; then implement tenant-scoped partner/contact/address lifecycle and isolation tests if WMS-owned. |

### CAP-004 — Inventory ledger, reservation and posting

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP004-F01 | Confirmed lifecycle gap | P0 | OPEN | Reservation exposes reserve/consume, but the reviewed source does not provide a complete release/reversal lifecycle for abandoned allocations or shipment cancellation. Design and test atomic reconciliation of shipment/allocation state, serial allocation, reserved quantity, picked quantity, idempotency and audit. No direct SQL decrement shortcut. |
| CAP004-F02 | Verification gap | P0 | IN PROGRESS | Ledger/balance/serial invariants have strong concurrency and rollback tests, but full reconciliation across cancellation, reversal, stock count, transfer, adjustment and reservation edge cases remains incomplete. Add MySQL invariant tests for each approved transition and rollback boundary. |
| CAP004-F03 | Business policy decision | P1 | DECISION REQUIRED | Valuation/costing and negative-stock behavior are not sufficiently specified for implementation. Define costing method, valuation timing, adjustment effects, and whether negative available/reserved stock is ever permitted before changing posting rules. |

### CAP-005 — Inbound receiving and putaway

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP005-F01 | Lifecycle gap + decision | P0 | OPEN | Receiving has create/add-line/post but no confirmed edit/cancel/reversal lifecycle. Putaway has create/ready/assign/start/confirm but no confirmed cancel/reopen/reversal lifecycle. Define immutable posting boundaries and compensating commands before implementation; test atomic ledger, serial and audit effects. |
| CAP005-F02 | Business policy decision | P1 | DECISION REQUIRED | Current receiving behavior is one-shot: positive expected quantity is an upper bound, over-receipt is rejected, under-receipt is accepted and receipt becomes terminal. Decide partial receipt continuation, discrepancy handling, and under-receipt acceptance before adding follow-up receipt commands. |
| CAP005-F03 | Verification gap | P1 | OPEN | Receiving/putaway still need complete route-level authenticated boundary, validation/error, rollback and concurrency coverage for all relevant commands. Existing partial-confirmation and tenant-isolation tests are useful but do not certify every HTTP and persistence branch. |
| CAP005-F04 | Regression verification gap | P1 | CLOSED | PR #547 merged (`d5809a8d7531ba21f9a3a15572c1659cc013e479`). `WmsPutawayManagementMySqlIntegrationTest.onlyAssignedMembershipCanStartAndConfirmPutawayTask` creates a second active same-tenant membership and proves wrong-assignee start/confirm are denied with task status, confirmation rows, ledger count and inventory balances unchanged. Source assignee enforcement was already present; this closes the missing negative-path evidence only. |

### CAP-006 — Outbound, picking, packing and shipping

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP006-F01 | Lifecycle gap | P0 | OPEN | Shipment schema includes cancellation state, but the reviewed service surface has no shipment cancel command/route. Design cancellation before and after allocation/picking, including reservation and serial release/compensation, then prove transaction and audit atomicity. |
| CAP006-F02 | Workflow gap + decision | P1 | OPEN | Short-pick closeout/reallocation, remaining-demand handling, and partial shipment dispatch are not established. Current ship behavior enforces full picked-versus-allocated reconciliation. Decide backorder/partial-dispatch policy and test all state/quantity transitions. |
| CAP006-F03 | Verification gap | P0 | IN PROGRESS | Packing has existing foreign-tenant serial and same-tenant package/session substitution coverage, so those tests must not be duplicated. Remaining route/query review must identify any uncovered parent-child, bulk-ID and shipment-allocation transition paths, then add only missing MySQL A/B tests with no-side-effect assertions. |

### CAP-007 — Transfer, stock count, adjustment and replenishment

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP007-F01 | Verification/decision | P1 | IN PROGRESS | Transfer already supports partial dispatch and partial receipt with GOOD/DAMAGED/SHORT reconciliation and independent dispatcher/receiver controls. Remaining work is to verify cancellation/hold/variance and compensation requirements; do not label partial transfer as missing. |
| CAP007-F02 | Verification gap | P1 | CLOSED | The current MySQL 8.4 integration suite covers snapshot/freeze/cancel, reservation and transfer blocking, overlapping count prevention, receipt/start concurrency, blind/open visibility, independent recount, serial identity, independent review/four-eyes approval, linked adjustment posting, no-variance completion, and tenant/parent-child negative cases. See `backend-capability-audit.md` §5.16. Closure is limited to stock-count lifecycle/persistence invariants; HTTP route matrix and adjustment reversal/SoD remain separate. |
| CAP007-F03 | Security/lifecycle decision | P0 | OPEN | Manual and count-linked adjustment paths have MySQL evidence in `WmsStockCountMySqlIntegrationTest`. Current rule is creator ≠ approver and creator ≠ poster; the approver may also post. Confirm whether three-person SoD (creator, approver, poster all distinct) is required. Post-posting reversal/compensating ledger semantics are not implemented. Preserve current role restrictions until the policy is approved and tested. |
| CAP007-F04 | Authorization gap | P1 | CLOSED | The implementation now treats assignment as the executor boundary. PR #546 merged (`c9bec88284c3eedb2b69750d73d8e753305a3b44`): `WmsReplenishmentTaskService.start` and `confirm` compare the authenticated membership to `assigned_to_membership_id` and fail closed with `AccessDeniedException`. `WmsReplenishmentPlanningMySqlIntegrationTest.onlyAssignedMembershipCanStartAndConfirmReplenishmentTask` proves a second active same-tenant member cannot start or confirm and cannot create confirmation or move inventory. Supervisor override is not implemented. |

### CAP-008 — Operational reporting

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP008-F01 | Product-scope decision | P1 | DECISION REQUIRED | Only operational-summary is currently exposed, with seven workflow status aggregates. Approve a report catalogue and define required reports versus future scope before adding endpoints. |
| CAP008-F02 | Verification gap | P0 | IN PROGRESS | PR #537 adds MySQL A/B isolation for the inventory-position query and all seven current workflow status aggregates. Reconcile any additional query/filter shapes discovered by the route audit; do not extend the claim to future reports, pagination/export or performance. |
| CAP008-F03 | API/performance gap | P1 | OPEN | Define date-boundary semantics, filters, stable pagination, export behavior, result limits and performance targets for the approved report catalogue; validate query plans against representative data volumes. |

### CAP-009 — Platform Administration

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP009-F01 | Confirmed identity gap | P0 | OPEN | Platform login throttle persistence is only an opt-in adapter foundation. A complete platform login HTTP flow, operator credential lifecycle, MFA and token issuance are not established. Keep throttle disabled until the full authentication and deployment policy is reviewed. |
| CAP009-F02 | Confirmed provisioning gap | P0 | OPEN | No real first operator has been provisioned or verified by this repository audit. V34 supplies bootstrap-state schema and the token cryptography service exists, but no production bootstrap-state consumer, secure delivery flow or password/MFA activation HTTP path is wired. Complete a single-use, time-bounded, securely delivered, auditable bootstrap without default credentials or automatic account creation. |
| CAP009-F03 | Verification gap | P0 | IN PROGRESS | The controller exposes 12 route methods for operator/tenant reads, role assignment/revocation, tenant lifecycle, support-grant decisions and one scoped metadata read. Persisted permission services exist, but the endpoint-specific positive/negative persisted-permission matrix is incomplete; there is no platform tenant-create or operator-login route. Prove tenant-audience token rejection, unauthorized operator denial and no service/DB side effects across all privileged routes. |
| CAP009-F04 | Verification/policy gap | P0 | PARTIAL | Support-grant lifecycle/evaluator and one tenant-metadata read consumer exist. Only that scope has a verified production consumer; additional scopes require an exact permission mapping, dedicated least-privilege consumer, audit and revocation/expiry race tests. No general impersonation/proxy access is implied. |

### CAP-010 — API contract, pagination and temporal semantics

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP010-F01 | Contract gap | P1 | OPEN | A consolidated, reviewed method/path/request/response/permission/error contract and generated/reviewed OpenAPI are not complete for all 21 controllers and 145 source mapping annotations. Picking, putaway, shipping and adjustment C1 command routes now have authenticated forwarding/denial HTTP evidence from PR #536; verify effective runtime mappings and complete endpoint-specific contracts rather than treating source annotation counts as runtime registration. |
| CAP010-F02 | Verification gap | P1 | IN PROGRESS | Pagination is heterogeneous: page objects, opt-in pagination, bare arrays and fixed-cap collections coexist. Verify count predicates, filters, stable ordering, offsets, caps and compatibility endpoint by endpoint; do not impose a blanket pagination rewrite. |
| CAP010-F03 | Contract/decision gap | P1 | OPEN | Tenant-local timezone and DST semantics for timezone-free `LocalDateTime` schedule fields remain unresolved. Tenant timezone can be changed without a policy for reinterpreting existing schedule values. Task-number generation uses tenant timezone although each warehouse also stores a timezone; define whether business dates follow tenant or warehouse timezone. Define IANA timezone, ambiguous/nonexistent local-time handling, timezone-change behavior and UTC wire/storage rules before client or worker changes. |
| CAP010-F04 | Verification gap | P1 | OPEN | Request-ID replay, changed-payload behavior, expectedVersion, concurrency and retention are command-specific. Outbound shipment allocation currently has no request/idempotency key, so a retried allocation request can add allocation/reservation effects again. Complete a mutation-by-mutation contract and test duplicate/replay/conflict behavior; a unique request ID is not automatically replay-safe idempotency. |
| CAP010-F05 | Error-contract / integration gap | P1 | IN PROGRESS | PR #552 maps `HttpRequestMethodNotSupportedException` to `405 METHOD_NOT_ALLOWED` and adds an authenticated route-level WMS MVC/security-chain test for the stable error envelope; PR #548 was closed as superseded after its standalone MockMvc body assertion failed. PR #549 orders platform-specific advice ahead of the broad WMS fallback and adds combined-advice MockMvc coverage. Full Spring Boot dual-security-chain integration remains unverified. |

### CAP-011 — Workers and operational readiness

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP011-F01 | Operational gap | P0 before production email enablement | OPEN | No worker-specific metrics, queue-age signals, dead-letter alert rules or health indicator were found in the repository. Confirm external monitoring or add secured aggregate, bounded-cardinality telemetry without personal data/secrets. |
| CAP011-F02 | Operational gap | P0 before production email enablement | OPEN | No tested operator runbook was found for SMTP outage, dead-letter review/replay, encryption-key rotation or DB transition failure. Create least-privilege, auditable procedures; no bulk reset/replay endpoint. |
| CAP011-F03 | Reliability gap | P1 | OPEN | Lease validation compares the lease to the largest individual SMTP timeout, not a proven total send deadline; no lease renewal exists. Establish a bounded total processing deadline or renewal design and test slow SMTP, JVM pause and competing replicas. |
| CAP011-F04 | Delivery semantics | P1 | CONFIRMED | Delivery remains at-least-once. The worker no longer schedules an immediate retry when SMTP returns successfully but persisting SENT fails; the processing lease is left for stale recovery. A duplicate remains possible after lease recovery because SMTP acceptance and the database transition are not atomic. Evaluate provider message IDs/reconciliation; do not claim exactly-once delivery. |
| CAP011-F05 | Operational gap | P1 | OPEN | No demonstrated graceful in-flight shutdown/drain policy or worker-only deployment/replica contract exists in the repository. Verify external topology or define lifecycle, shutdown timeout, replica and clock synchronization policy. |
| CAP011-F06 | Data/privacy policy | P1 | DECISION REQUIRED | No outbox retention/archive/purge policy was found. Define retention for SENT/DEAD_LETTER rows and recipient metadata, privacy basis, archive and secure deletion before production volume grows. |
| CAP011-F07 | Reliability/operations | P2 | OPEN | Retry backoff is deterministic and no provider bounce/delivery reconciliation path was found. Decide whether jitter and provider webhooks/bounce handling are required; test only after the delivery SLO/provider contract is defined. |

### CAP-012 — SaaS entitlement, subscription and billing

| ID | Type | Priority | Current status | Finding and closure evidence |
|---|---|---:|---|---|
| CAP012-F01 | Separate program | P2 | NOT STARTED | Subscription lifecycle, plans, entitlements, usage metering, billing and cross-product provisioning belong to the Central Platform/SaaS program. Define product ownership and contracts separately; do not couple WMS inventory/security readiness to an unfinished billing platform. |

## 3. Counts and interpretation

This baseline contains **42 tracked work items** (two regression/authorization findings are now closed by post-baseline merged PRs #546 and #547; the register count is unchanged):
- 1 governance item (CAP-001)
- 33 WMS capability/security/API work items (CAP-002–CAP-010)
- 7 worker/operations work items (CAP-011)
- 1 separate SaaS program item (CAP-012)
- The remaining rows are distributed across CAP-003–CAP-008 as shown above; CAP-005-F04 is a regression-test gap for existing putaway assignee enforcement; CAP-007-F04 tracks missing replenishment assignee enforcement/policy; CAP-010 includes the explicit error-contract integration finding CAP010-F05.

The count is not “39 bugs”. It includes confirmed missing capabilities, verification work, and decisions. Some items may split into multiple implementation PRs after route-level discovery; others may close through an explicit scope decision and verified evidence. Do not report a closed count from PR count or number of tests.

## 4. Execution order

1. **P0 security:** CAP002-F01/F02/F03/F06, CAP006-F03, CAP008-F02, CAP009-F01/F02/F03/F04.
2. **P0 inventory integrity:** CAP004-F01/F02, CAP005-F01, CAP006-F01, CAP007-F03.
3. **P1 workflow and decisions:** CAP002-F04/F05, CAP003-F01, CAP004-F03, CAP005-F02/F03/F04, CAP006-F02, CAP007-F01/F02/F04, CAP008-F01/F03.
4. **P1 API and operations:** CAP010-F01–F05 and CAP011-F03–F06.
5. **Separate product program:** CAP012-F01.

Parallel work is allowed only when branches do not overlap migrations, shared authorization policy, the same workflow state machine, or the same documentation files. Each code PR must include tests and update this register plus its canonical contract/audit.

## 5. Explicit safety and product-decision gates

- Tenant MFA and platform MFA remain disabled by default until complete flows, enforcement, deployment secrets and operational recovery are reviewed.
- Do not grant `WMS_INVENTORY_POST` to a role or weaken SoD/Owner policy as part of routine gap closure.
- Do not implement reservation release, shipment cancellation, receiving reversal, putaway reversal, stock-count correction or adjustment reversal without approved compensating-ledger semantics.
- Do not invent costing, negative-stock, partial-receipt, backorder or partial-dispatch policy.
- Do not enable production email delivery without monitoring, runbook, secret provisioning, retention and shutdown policy.
- No claim of production readiness or “zero gaps” follows from this register. A fresh source audit is required after the current findings are closed.
