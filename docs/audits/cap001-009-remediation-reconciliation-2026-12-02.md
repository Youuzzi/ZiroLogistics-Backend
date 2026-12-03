# CAP-001–009 Remediation Status Reconciliation (2026-12-02)

**Source baseline:** repository `main` at the 2026-12-02 reconciliation checkpoint (historical; later mainline changes are recorded in the 2026-12-04 reconciliation).
**Purpose:** Reconcile the earlier capability register and current CAP-009 audit with merged-main evidence and open PR work.
**Status:** Governance/source reconciliation; not a completion certification and not an implementation authorization.
**Rule:** An open PR, even with green CI, is not merged-main behavior. A test-only PR closes only the exact verification gap it covers, not the underlying feature gap.

## 1. Executive status

- No CAP-001–009 capability is marked COMPLETE by this reconciliation.
- CAP-001 is an ongoing governance obligation: keep evidence, status, docs and remediation traceability current.
- CAP-002, CAP-004, CAP-005, CAP-006 and CAP-007 retain P0 security/data-integrity workstreams from the current capability audit. Their historical findings must be revalidated at route/service/SQL/test level before implementation.
- CAP-003 and CAP-008 remain P1 scope/feature workstreams. CAP-003 needs an approved master-data ownership contract; CAP-008 needs an approved report catalogue and non-functional targets.
- CAP-009 remains IN PROGRESS with explicit security/product decisions and bootstrap safety gates.
- CAP-010 and CAP-011 are separate open audit PRs (#503 and #504); neither changes current `main`.

## 2. Mainline status versus open PR evidence

The following open PRs were checked against their exact head commits on 2026-12-02:

| PR | Scope | Exact-head CI | Mainline effect |
|---|---|---|---|
| #499 | Platform operator role governance denial/no-side-effect test | Backend CI, CodeQL and authenticated DAST green | Not merged; test evidence is not yet on main |
| #501 | Authenticated operational-summary route test | Backend CI, CodeQL and authenticated DAST green | Not merged; does not add report catalogue, filters, exports or analytics capabilities |
| #503 | CAP-010 API contract documentation audit | Backend CI, CodeQL and authenticated DAST green | Not merged; docs-only audit |
| #504 | CAP-011 worker/operations documentation audit | Draft; no workflow runs reported for current head | Not merged; docs-only audit |
| #506 | Inventory master-data anonymous HTTP auth matrix (14 additional route tests) | No workflow runs/checks reported for current head | Not merged; test-only evidence, not yet on main |
| #507 | Platform services reject WMS principal before permission/DB/mutation | No workflow runs/checks reported for current head | Not merged; test-only CAP-009 evidence |

Do not describe these open-PR checks as current-main verification. Recheck the exact PR head and required checks before any merge.

## 3. CAP-by-CAP reconciliation

### CAP-001 — Baseline, evidence and governance

**Mainline status:** governance baseline exists; ongoing.

- `docs/audits/backend-capability-audit.md` defines conservative status vocabulary and rejects completion percentages based on file/test counts.
- The remediation program already requires current-main revalidation, explicit classification, approved business contracts, correct-layer regression tests, docs updates and exact-head CI.
- This reconciliation adds a dated checkpoint but does not establish feature completion.

**Next:** maintain one traceable finding ID per gap, link source/test evidence and PRs, and update only after merge plus mainline recheck.

### CAP-002 — Identity, membership, RBAC and tenant isolation

**Mainline status:** implemented foundations with partial verification; P0.

Current capability register identifies identity/membership, tenant RBAC, permission policy and security boundaries. The current CAP-009 source audit additionally establishes the separate platform principal/security plane and warns against cross-plane authority inheritance.

Open PR #499 contains a persisted-actor denial/no-side-effect test, with Backend CI, CodeQL and DAST green on its exact head. It remains open and must not be counted as merged evidence. Its scope is narrow: it does not close the full route-to-permission matrix, membership lifecycle, tenant A/B query coverage, platform MFA, or single-operator UMKM operating-profile decision.

**Next verification:** reconcile each controller → principal → service permission → SQL tenant predicate → audit mutation → negative test. Keep self-assignment, owner restrictions and separation-of-duties intact. Treat the single-operator operating profile as a product/security decision, not permission to bypass governance.

### CAP-003 — Supplier, customer and carrier master data

**Mainline status:** PARTIAL; candidate missing capability; P1.

The capability audit records tenant-owned `business_partners`, roles, addresses and contacts in the schema and records workflow consumption of these rows. It found no corresponding production partner CRUD application service or HTTP controller at its source checkpoint; workflow tests seed partner rows directly with SQL.

**Next:** revalidate the current tree for service/controller/API additions, then decide whether WMS owns partner lifecycle or an explicitly documented external master-data system does. Do not add CRUD until ownership, uniqueness, status, contact/address lifecycle, audit and tenant-scope contracts are agreed.

### CAP-004 — Inventory, reservation and posting integrity

**Mainline status:** PARTIAL; P0.

The capability audit identifies dedicated posting, balance/ledger, reservation and serial lifecycle services. It records a reservation lifecycle gap: reserve/consume exist, but release/reversal was not found at that checkpoint. It also leaves cancellation compensation, allocation reconciliation, valuation/costing scope and negative-stock policy unresolved.

**Next:** revalidate current reservation call sites and workflow compensation before proposing changes. Define the ledger invariant and expected behavior for release, cancellation, expiry and reversal first. Do not infer accounting/valuation semantics or permit negative stock by default.

### CAP-005 — Inbound receiving

**Mainline status:** implementation baseline; completeness partial; P0.

The current capability register identifies list/get/create/add-line/post as the known service surface at its checkpoint and flags edit/cancel/reversal, discrepancy, partial/over-receipt and lot/serial lifecycle for review. Posted receipts may be intentionally immutable; absence of an edit route is not automatically a defect.

**Next:** verify current service and schema state transitions, then obtain a business decision on discrepancy and compensation. Preserve immutable posting and append-only correction where required; do not mutate posted stock silently.

### CAP-006 — Putaway

**Mainline status:** implementation baseline; completeness partial; P0.

The capability register identifies create/ready/assign/start/confirm and flags cancel/reopen/reversal, partial execution, task generation and location recommendation for review. Existing CAP-010 evidence separately documents the putaway plannedAt temporal field and request/retry behavior.

**Next:** distinguish operationally valid cancellation before movement from compensation after movement. Revalidate task state transitions, stock movement, serial/lot assignment and MySQL idempotency before implementing any missing command.

### CAP-007 — Outbound, picking, packing, shipping and stock control

**Mainline status:** implementation baseline; multiple P0 verification/design workstreams.

The current capability register records known route/service surfaces and unresolved cancellation/partial dispatch, allocation, reservation release, tracking/return, transfer, stock-count and adjustment edge cases. Existing targeted MySQL tests provide meaningful evidence for selected concurrency and rollback scenarios; they do not certify every lifecycle transition or route authorization.

**Next:** split by bounded workflow. Revalidate each transition against inventory posting and reservation invariants, then test positive/negative HTTP boundary, tenant substitution, duplicate command, concurrent transition and audit rollback. Do not add generic cancel/reopen endpoints across domains without domain-specific compensation semantics.

### CAP-008 — Operational reporting

**Mainline status:** PARTIAL; P1.

The current source audit identifies one read-only operational summary aggregating seven workflow status groups and a current-position inventory aggregate. It is not a historical or comprehensive report catalogue. No report-specific date-window filters, exports, scheduled report jobs or saved reports were established in that audit.

Open PR #501 adds authenticated HTTP route test coverage and has green Backend CI, CodeQL and DAST on its exact head. It remains open and does not implement missing report capabilities.

**Next:** after PR #501 is merged and mainline rechecked, update the HTTP evidence only. Separately obtain product approval for required reports, filters/date semantics, pagination/export, data freshness and performance targets. Do not build an unrestricted analytics subsystem based only on the existence of an operational summary.

### CAP-009 — Platform administration

**Mainline status:** IN PROGRESS; P0 security/product gates and P1/P2 architecture gaps.

Current source audit establishes a bounded platform controller and service-level persisted permission evaluation. The detailed CAP-009 audit records:
- Six agreed role codes, but only the reserved Owner permission mapping is established; the complete six-role permission matrix remains a product decision.
- Platform JWT is disabled by default.
- Login HTTP and complete MFA/recovery/step-up orchestration are incomplete.
- No concrete production login-throttle adapter at the 2026-12-02 checkpoint (superseded by merged PR #531, which adds an opt-in platform MySQL adapter; see the CAP-009 audit addendum) is confirmed.
- V34 first-owner bootstrap state remains `NOT_STARTED`; no first Platform Owner is provisioned.
- Authenticated negative HTTP permission/MFA matrix is incomplete.
- Operator invite/activation/suspend/disable lifecycle is absent.
- Production key separation/rotation cannot be verified from source.
- Support-grant governance exists, but only tenant metadata read has a verified consumer.

PR #499 is narrow test evidence and remains open. It does not authorize role seeding or close CAP-009 as a whole.

**Safety gates:** do not provision an operator, create credentials, grant roles, enable platform JWT, alter production secrets, or expand support scopes as part of routine audit work. The six-role matrix and first-owner procedure require explicit review/approval.

## 4. Cross-CAP dependency and priority map

| Priority | Workstream | CAP | Gate |
|---|---|---|---|
| P0 | Permission and tenant-isolation traceability; identity/membership lifecycle | CAP-002 | Route-to-service-to-query evidence and negative tests |
| P0 | Reservation release/reversal and posting compensation | CAP-004 | Approved ledger and stock invariants |
| P0 | Receiving discrepancy/partial/correction semantics | CAP-005 | Approved receipt lifecycle and stock compensation |
| P0 | Putaway partial/cancel/reversal semantics | CAP-006 | Approved movement and serial/lot invariants |
| P0 | Outbound/picking/packing/shipping/transfer/count/adjustment edge cases | CAP-007 | Domain-specific transitions, idempotency, audit and concurrency |
| P0 | Platform login/MFA/throttle/authorization verification | CAP-009 | Security design and route-level persisted-state tests |
| P1 | Partner master-data ownership and lifecycle | CAP-003 | Ownership decision |
| P1 | Reporting catalogue and non-functional requirements | CAP-008 | Product scope decision |
| P1 | Capability register and evidence governance | CAP-001 | Continuous, no one-time completion |

CAP-010 API contract and CAP-011 worker/operations audits are cross-cutting evidence lanes. They inform the above work but do not replace domain acceptance criteria.

## 5. Execution rules and next actions

1. Keep CAP-010 (#503) and CAP-011 (#504) separate from runtime remediation.
2. Recheck and merge #499 and #501 only after review, exact-head green checks and explicit merge direction; then update this register with their narrowly scoped evidence.
3. Select the next CAP-002 P0 verification gap and trace it end-to-end before implementing.
4. In parallel, prepare design-only acceptance proposals for CAP-004 through CAP-007 where business semantics are missing.
5. Obtain product decisions for CAP-003 partner ownership, CAP-008 report scope and CAP-009 role policy.
6. Revalidate every historical gap against current `main` before creating implementation PRs.
7. Never mark a CAP VERIFIED/COMPLETE because an audit PR or test-only PR merged. Require approved scope, implementation, correct-layer regression evidence, docs and mainline verification.

## 6. Explicit non-claims

This reconciliation does not claim:
- all CAP-001–009 gaps have been revalidated in full;
- any open PR is merged or part of mainline;
- all WMS workflows are functionally complete;
- platform authentication, bootstrap, role policy or production readiness is complete;
- all historical cancellation/reversal candidates are confirmed defects;
- any financial valuation, billing, partner ownership or report catalogue has been approved.

**Overall disposition:** CAP-001–009 remain active governance/remediation work. P0 security and inventory integrity lanes take precedence over new feature expansion; product decisions remain explicit blockers where semantics are not yet approved.
