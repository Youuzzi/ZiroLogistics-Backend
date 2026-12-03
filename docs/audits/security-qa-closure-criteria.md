# Security and QA Verification Status

**Snapshot date:** 2026-11-30 (historical QA evidence snapshot; not the live 2026-12-04 status)
**Main checkpoint at snapshot:** `025342b619b7bbfbd23dc6a16dc9f99a8d8e591b` (2026-11-30; historical). For live 2026-12-04 implementation status, use the [Stage 16 master tracker](../roadmap/stage16-master-roadmap-tracker.md) and [Backend Documentation Reconciliation](backend-documentation-reconciliation-2026-12-04.md).
**Disposition:** Documentation refresh PR #367 and filename/content standardization PR #368 are merged. This document records the remaining backend security/QA backlog; frontend foundation can proceed with synthetic data behind replaceable adapters after the handoff is accepted. Security and QA are not certified complete and production readiness is not asserted.

## Latest completed security PRs

Mainline additions since the previous snapshot: #433 merged tenant recovery-code persistence/atomic consumption; #434 merged bounded platform operator/tenant inventory reads; #436 merged POS–WMS integration readiness documentation only; #437 merged MySQL tenant-isolation tests for picking/packing assignee membership; #438 merged the WMS Central Platform source audit and architecture reconciliation; #439 merged the Stage 16 tracker reconciliation. These are scoped changes, not Stage 16 closure.

| PR | Scope | PR checks |
|---|---|---|
| #358 | Tenant MFA factor lifecycle persistence | Backend CI, CodeQL, DAST, OSV passed; merged |
| #366 | JWT cross-signature boundary tests | Backend CI, CodeQL, DAST, OSV passed; merged |

PR #358 merge commit: `6b1432a768385e5cc745ace642051de56e7dd8da`.
PR #366 merge commit and current main checkpoint: `148177826c5eebd56b6134851e5d901809549448`.

Earlier merged slices include #354, #355, #357, #362, #364 and #365. See the backend maintenance handoff and Stage 16 master tracker for the current merged scope and evidence boundaries.

## Current verified conclusions

- The tenant and platform JWT decoders reject tokens signed by the other trust domain in real RSA cross-signature tests.
- Tenant credential-version enforcement, factor lifecycle persistence and recovery-code persistence/atomic consumption are implemented; end-to-end MFA orchestration remains incomplete.
- Inventory mutation final-write predicates include tenant identifiers in the reviewed balance and serial write boundaries.
- Selected warehouse, inventory, inbound, transfer, replenishment, stock-count, and outbound fulfillment source reviews did not confirm a concrete cross-tenant vulnerability in the inspected paths.
- Platform support-grant request/approval/rejection/revocation governance is present, with bounded duration and only the tenant-metadata read scope backed by a production consumer.
- The platform control-plane API now exposes bounded operator/tenant inventory reads in addition to the previously merged governance commands; platform JWT remains disabled by default.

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

## Mainline reconciliation (2026-11-30)

- PR #437 is merged. Its MySQL 8.4 tests reject a tenant-B membership assigned to a tenant-A picking task or packing session and assert no workflow-status, assignee or audit side effects.
- PR #438 is merged and adds the WMS Central Platform source audit plus architecture/documentation reconciliation.
- PR #439 is merged and updates the Stage 16 master tracker with #437 evidence and current lane status.
- This document intentionally reports only merged-main evidence. Open PRs and their CI states are excluded from this mainline snapshot.

## Important qualification

The successful PR checks listed above are evidence for those PR heads. They do not imply that every backend route, security control, operational workflow, or production control is complete. The documentation cleanup PRs are merged; the remaining backend security/QA work is a separate prioritized backlog. Frontend foundation does not imply real-account or privileged integration is safe. This is not a declaration that backend security or production readiness is complete.
