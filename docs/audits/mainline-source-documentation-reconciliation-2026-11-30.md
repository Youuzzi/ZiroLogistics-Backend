# Mainline Source-to-Documentation Reconciliation — 2026-11-30

**Repository:** `Youuzzi/ZiroLogistics-Backend`

> **Historical checkpoint (2026-11-30).** This report records the source and documentation state at its named commit. It is superseded for live repository status by the [2026-12-04 Backend Documentation Reconciliation](backend-documentation-reconciliation-2026-12-04.md); retain this document as evidence of the earlier reconciliation.
**Source baseline:** `main` at `56f98bdf9e42a54e34561b4a418bcb51cdedee2a` (latest merged WMS source change in this audit)
**Documentation baseline:** `main` at `025342b619b7bbfbd23dc6a16dc9f99a8d8e591b`
**Scope:** Merged-main source, migrations, tests, canonical documentation, current roadmap/handoff, and dated audit documents whose old findings could be mistaken for current implementation status. Open PR branches are excluded.

## 1. Mainline inventory verified

The repository tree at the audited mainline contains:

| Inventory | Count / value |
|---|---:|
| Production Java files | 221 |
| Java test files | 164 |
| WMS Flyway migrations | 35 (V1–V35) |
| Markdown files under `docs/` | 109 |
| WMS tenant HTTP controller classes | 20 |
| Tenant controller mapping annotations recorded by the route inventory | 132 |
| Runtime database | `zirologistics_wms` |
| Runtime | Java 21, Spring Boot 3.5.16, MySQL 8.4, Flyway 11.20.3 |

The route mapping count is derived from the per-controller source inventory. It is not an effective Spring runtime mapping dump and does not certify every route.

## 2. Merged implementation facts reconciled into documentation

- **Tenant MFA recovery codes — #433:** the keyed-digest storage port and MySQL adapter now support transactional recovery-set replacement and atomic one-time consumption, with MySQL integration coverage. This is persistence, not a complete recovery/enrollment workflow.
- **Platform management reads — #434:** bounded operator/tenant inventory read routes, safe projections, persisted permission checks, MySQL integration tests and initial HTTP security tests are merged. Platform JWT remains disabled by default.
- **Picking/packing membership isolation — #437:** MySQL tests reject foreign-tenant membership assignment to picking tasks and packing sessions and assert no workflow or audit side effects.
- **Opt-in pagination — #395 and #401:** warehouse/location collections and item master listing have bounded opt-in pagination while preserving legacy response behavior when the new parameters are absent.
- **Platform MFA replay schema — V35:** `platform_operator_mfa_credentials.last_accepted_time_step` is persisted with an enrollment consistency check. This is a schema primitive, not proof of end-to-end platform MFA orchestration.
- **Platform control-plane command routes — #420, #426 and #428:** role governance, tenant lifecycle, support-grant operations, scoped metadata reads, conflict/error handling and controller-route tests are represented in the current source audit and API contract.

## 3. Mainline documentation corrections made in this reconciliation

The documentation branch updates the following groups:

- Runtime and migration references: V1–V35 are immutable; future migrations begin at V36.
- Tenant MFA contract: distinguishes recovery-code persistence from the still-missing user-facing lifecycle/orchestration.
- Platform administration and HTTP contract: records the production bounded management controller and read API while preserving missing login/MFA/bootstrap and full permission-policy gaps.
- Central Platform source audit and architecture: updates the WMS source baseline, records V35, and distinguishes the transitional WMS-local control plane from the future Central Identity/Platform.
- Tenant-isolation baseline and route inventory: updates the source checkpoint, 20-controller/132-mapping inventory and #437's specific picking/packing membership evidence.
- API and pagination guidance: records #395/#401 opt-in page behavior and endpoint-specific limits.
- Stage 16 tracker and security/QA status: removes stale pending-state descriptions of already-merged #437 and records only merged-main evidence.
- Historical audit documents: adds explicit snapshot/superseded notices where old statements about missing platform controllers, missing recovery-code adapters, old route counts, or old pagination behavior could be misread as current truth.
- README and documentation index: refreshes mainline milestones and points readers to current canonical source audits and trackers.

## 4. Current implementation boundaries — do not overstate readiness

| Area | Mainline status |
|---|---|
| Tenant MFA | Persistence foundations including recovery-code storage exist; end-to-end enrollment, recovery orchestration, step-up orchestration, HTTP integration and privileged-service proof consumption remain incomplete. MFA stays disabled by default. |
| Tenant isolation | Selected MySQL A/B and HTTP/service tests exist, including #437; complete route-to-query, nested/bulk, worker, concurrency and all-route negative coverage remain open. **PARTIALLY VERIFIED.** |
| Platform role vocabulary | The six internal role codes and intended boundaries are agreed; the global canonical catalogue service and complete six-role permission matrix are not implemented. |
| Platform management API | Bounded read and governance routes exist; this is not a complete Central Platform API or product adapter. |
| Platform authentication/MFA | Credential/JWT primitives and replay-watermark schema exist; login HTTP, complete MFA/recovery lifecycle, concrete throttle adapter and bootstrap remain incomplete. |
| Support grants | Governance and one production tenant-metadata read consumer exist. Other scopes have no production consumers and remain unavailable. |
| Platform bootstrap | V34 bootstrap state remains `NOT_STARTED`; no Platform Owner/operator credentials are provisioned. |
| Central Identity / Central Platform | Not implemented as independent services; WMS-local platform persistence is transitional. |
| POS / CMS | Not audited by this WMS repository audit. |
| Production readiness | Not certified. Green CI and selected integration tests do not establish deployment, secrets, backup/restore, monitoring or incident readiness. |

No P0 Stage 16 priority is declared complete by this reconciliation.

## 5. Verification boundary

This pass used the GitHub main tree, source/migration/test inventories, focused source and test evidence, current canonical documents, and targeted searches for stale implementation statements. It reconciles documentation with merged repository state; it does not execute the application against a production deployment, inspect external secrets or user databases, or independently re-run every historical test/audit. Historical source reviews retain their original scope and are not upgraded into current certification.

Open PRs were deliberately excluded. Their source and CI status must not be used to describe current mainline behavior until merged.
