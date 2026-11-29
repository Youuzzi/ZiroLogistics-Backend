# Security and QA Verification Status

**Snapshot date:** 2026-11-30  
**Main checkpoint:** `5b8e9a293e25a0480779a3629d46f58c2782f234`  
**Disposition:** Documentation refresh PR #367 and filename/content standardization PR #368 are merged. This document records the remaining backend security/QA backlog; frontend foundation can proceed with synthetic data behind replaceable adapters after the handoff is accepted. Security and QA are not certified complete and production readiness is not asserted.

## Latest completed security PRs

Mainline additions since the previous snapshot: PR #433 merged tenant recovery-code persistence/atomic consumption; PR #434 merged bounded read-only platform operator/tenant inventory APIs; PR #436 merged the POS–WMS integration readiness architecture document only. All three had Backend CI, CodeQL and authenticated DAST green on their reviewed PR heads before merge. These are scoped changes, not Stage 16 closure.

| PR | Scope | PR checks |
|---|---|---|
| #358 | Tenant MFA factor lifecycle persistence | Backend CI, CodeQL, DAST, OSV passed; merged |
| #366 | JWT cross-signature boundary tests | Backend CI, CodeQL, DAST, OSV passed; merged |

PR #358 merge commit: `6b1432a768385e5cc745ace642051de56e7dd8da`.  
PR #366 merge commit and current main checkpoint: `148177826c5eebd56b6134851e5d901809549448`.

Other recent merged slices include #354, #355, #357, #362, #364, and #365. See the backend maintenance handoff for scope and evidence boundaries.

## Current verified conclusions

- The tenant and platform JWT decoders reject tokens signed by the other trust domain in real RSA cross-signature tests.
- Tenant credential-version enforcement and MFA lifecycle persistence are implemented.
- Inventory mutation final-write predicates include tenant identifiers in the reviewed balance and serial write boundaries.
- Selected warehouse, inventory, inbound, transfer, replenishment, stock-count, and outbound fulfillment source reviews did not confirm a concrete cross-tenant vulnerability in the inspected paths.
- Platform support-grant request/approval/rejection/revocation governance is present, with bounded duration and read-only scope allowlisting in the governance service.

## Open verification and implementation work

| Area | Current status | Required next evidence |
|---|---|---|
| Tenant MFA | Persistence foundation merged (#433 recovery-code adapter included); orchestration incomplete; MFA disabled by default | Enrollment, TOTP verification, step-up, recovery, one-time transactional proof consumption, MySQL replay/concurrency tests |
| Support grants | Governance plus a bounded tenant-metadata read consumer; no general support proxy/impersonation | Separate scoped support principal, per-access grant enforcement, expiry/revocation/tenant-state checks, audit and negative MySQL tests |
| Platform administration | Dedicated platform security boundary and command/read APIs exist; first platform operator still not provisioned | Controlled one-time operator provisioning, permission and MFA enforcement, HTTP boundary tests |
| Tenant isolation | Selected source reviews and tests | Complete route-to-query map; nested/bulk foreign-ID and concurrent MySQL tests |
| Operational workflows | Selected tests and source reviews | Shipping/picking/packing transition races, rollback, audit failure, inventory posting delegation |
| DAST | Limited authenticated route coverage | Expand safely to high-risk write routes using disposable identities and data |
| Performance | Read-only baseline only | Representative inbound, posting, picking, packing, and shipping workloads |
| Production operations | Not established | Secrets/key rotation, monitoring, backup/restore, DR and deployment runbooks |

## Closure criteria for resuming backend security work

1. Reconcile the current source and tests before implementing each backlog item.
2. Fix confirmed high-risk defects with focused regression tests.
3. Complete tenant MFA orchestration before enabling tenant MFA.
4. Implement support-grant enforcement before treating grants as access.
5. Complete the required route-to-query and nested-resource tenant-isolation tests.
6. Provision Platform Administrator and tenant identities only through reviewed, controlled bootstrap procedures.
7. Keep deployment and production-readiness approval separate from this engineering handoff.

Historical detailed PR/CI/DAST/k6 evidence is retained in [Historical QA Closure Evidence](security-qa-evidence-history-2026-11-23.md), and the original early-stage test/tooling baseline is retained in [Historical QA and Security Baseline](security-qa-initial-baseline-history-2026-11-20.md). Both are provenance archives, not current verification status.

## Active CI and regression findings (2026-11-30)

- PR #435's first Backend CI run failed in `WmsOutboundShipmentMySqlIntegrationTest.pickingRejectsMixedTenantSerialIdsWithoutChangingPickingOrInventoryState`. The failure is in the test assertion SQL, not a confirmed application defect: `picking_task_line_serials` has `picking_task_line_id`, not `picking_task_id`. The query was corrected to join `picking_task_lines` and filter by its `picking_task_id` in commit `342f54e103014f79769e0dd906e5621007bae27e`; fresh CI is pending.
- PR #437 adds MySQL coverage for foreign-tenant membership assignment to picking and packing. CodeQL and authenticated DAST passed on its current head; Backend CI remains in progress. It is not merge-ready until Backend CI finishes and mergeability is recalculated against current `main`.
- Older open PR branches #417 and #429 overlap work merged through #433 and #434 respectively; do not treat the old PR numbers as current implementation evidence.

## Important qualification

The successful PR checks listed above are evidence for those PR heads. They do not imply that every backend route, security control, operational workflow, or production control is complete. The documentation cleanup PRs are merged; the remaining backend security/QA work is a separate prioritized backlog. Frontend foundation does not imply real-account or privileged integration is safe. This is not a declaration that backend security or production readiness is complete.
