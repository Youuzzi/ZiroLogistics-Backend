# Backend Documentation Reconciliation — 2026-12-05

**Mainline checkpoint:** `02f3f73523d960c1cf781d82b9873140d627241c`
**Review date:** 2026-12-05
**Scope:** WMS backend repository, source-first review of production Java, test Java, migrations, runtime configuration, CI workflows and active documentation entry points.

This document supersedes the live-status portions of the [2026-12-04 reconciliation](backend-documentation-reconciliation-2026-12-04.md). The 2026-12-04 file is retained as a historical evidence snapshot; its statements about PR #530 being open remain accurate only for that earlier checkpoint.

## 1. Current repository inventory

The recursive Git tree at the checkpoint was complete (not truncated).

| Area | Count |
|---|---:|
| Repository blobs | 593 |
| Production Java files | 231 |
| Test Java files | 170 |
| Files under `docs/` | 132 |
| Markdown files under `docs/` | 130 |
| Flyway migrations | 37 (V1–V37) |
| Production controllers | 21 |
| Source mapping annotations in the CAP-010 inventory | 145 |

Counts describe repository paths. They are not test-method totals, code coverage, or a runtime endpoint registry.

## 2. Mainline PR and CI reconciliation

| PR | Mainline result | Documentation consequence |
|---|---|---|
| [#535](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/535) | Merged 2026-12-03; documentation reconciliation | Historical 2026-12-04 reconciliation was based on an earlier source checkpoint. |
| [#536](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/536) | Merged 2026-12-04 as `932125a6236924eadb34308b1d6c3507ac2b1fbe` | Authenticated C1 HTTP boundary coverage for picking, putaway, shipping and adjustment is now mainline evidence. The master gap register was introduced/refreshed. |
| [#537](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/537) | Merged 2026-12-04 as `170e3f9ca8f903cb1f07d126040f7c497d38e3e0` | MySQL A/B reporting tenant-isolation evidence covers inventory position and all seven workflow-status aggregates. |
| [#539](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/539) | Merged 2026-12-04 | Avoids immediate retry after SMTP acceptance when SENT persistence fails; leaves the lease for stale recovery. Delivery remains at-least-once. |
| [#530](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/530) | Closed without merge | Do not count its branch or checks as mainline evidence. The relevant C1 HTTP boundary work is represented by merged PR #536. |
| [#544](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/544) | Merged 2026-12-05 as current mainline checkpoint | Argon2 benchmark/concurrency tests now carry the adversarial tag; Backend CI timeout increased from 25 to 60 minutes. |

Mainline checks for `02f3f73523d960c1cf781d82b9873140d627241c`:
- [Backend CI](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648865) — success: 822 tests, 0 failures, 0 errors, 2 skips (the two opt-in Argon2 probes); full regression/package, entry-point verification and Docker image build completed.
- [CodeQL](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648717) — success.
- [Automatic Dependency Submission](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648641) — success.
- PR #544 authenticated DAST also passed on its PR head.

The Argon2 probes remain guarded by `wms.argon2.benchmark=true` and `wms.argon2.concurrency=true`; tagging them adversarial does not make the normal CI run execute those opt-in probes.

## 3. Source-first findings that documentation must preserve

### 3.1 Tenant MFA

Tenant enrollment, TOTP verification, recovery-code digest persistence, reauthentication grants, replay protection and step-up challenge/proof persistence foundations exist. However, no tenant MFA HTTP controller, production step-up proof orchestrator/consumer, complete recovery-code user flow, or privileged-service fresh-MFA enforcement was found. The tenant permission risk registry's C1 fresh-MFA metadata is not consumed by the action services. P0.1 remains IN PROGRESS and MFA remains disabled by default.

### 3.2 Tenant isolation

Current source has strong tenant-scoped access resolution, composite tenant relationships and MySQL evidence across many inventory/workflow paths. PR #536 adds authenticated C1 route-boundary evidence; PR #537 adds reporting A/B isolation. The full route → service → SQL → persistence matrix and async/command-runner identity propagation are not certified. P0.2 remains IN PROGRESS.

### 3.3 Support grants

Support-grant lifecycle and one production consumer for `TENANT_METADATA_READ` exist. The consumer rechecks operator permission, tenant, scope, grant state/expiry, recent MFA and transactional audit. Do not describe this as general impersonation or proxy access.

### 3.4 Platform administration and HTTP API

The platform controller exposes 12 route methods for operator/tenant reads, role assignment/revocation, tenant lifecycle, support-grant decisions and one scoped metadata read. The platform permission evaluator enforces persisted permissions and recent MFA for high/critical permissions.

Platform credential-authentication, token, bootstrap-token, TOTP, encryption and login-throttle foundations exist, but the production platform login/MFA/bootstrap composition is not complete. V34 bootstrap-state and V35 replay-watermark schema are not proof of a wired application flow. WMS tenant provisioning is available through a guarded command-runner/service path, and `WmsPlatformBootstrapService` bootstraps a WMS tenant owner on a fresh database; neither is Platform Owner/operator provisioning or a platform tenant-create HTTP endpoint. P0.4/P0.5 remain incomplete.

### 3.5 Inventory and operational workflows

Inventory posting is centralized and transactionally validates stock, reservation, serial and tenant references. Inbound, putaway, outbound, picking, packing, shipping, transfer, stock count, adjustment and replenishment have meaningful source/test coverage. Important open lifecycle boundaries remain:
- reservation exposes reserve/consume but no release/reversal path;
- outbound shipment has no cancellation/compensation path;
- outbound allocation has no request/idempotency key;
- receiving and putaway have no complete cancel/reversal lifecycle;
- post-posting adjustment reversal is not implemented.
Manual adjustment itself has MySQL evidence in `WmsStockCountMySqlIntegrationTest` for baseline, reserved stock, rollback, tenant isolation and creator/approver/poster separation. Current rule is creator ≠ approver and creator ≠ poster; the approver may also post. Any stricter three-person SoD requirement is a product/security decision.

### 3.6 API and temporal maturity

- Pagination remains heterogeneous: selected endpoints have page/size support; many workflow lists return bounded bare arrays with fixed limits.
- WMS error advice lacks an explicit 405 mapping and may return a generic 500 for unsupported methods. When both WMS and platform JWT chains are enabled, advice precedence may cause the higher-precedence WMS advice to intercept platform errors; this needs an integrated test.
- No runtime OpenAPI generator dependency was found. The DAST OpenAPI YAML is not a complete generated contract.
- Tenant timezone validation and tenant-local business-date logic exist. Several scheduled fields remain timezone-free `LocalDateTime`; tenant-local/DST/wire/storage semantics remain unresolved.
- The replenishment MIN_MAX planner is API-invoked, not a scheduled worker. The email outbox is the only production `@Scheduled` worker found.

See [Backend Source and Test Audit (2026-12-05)](backend-source-test-audit-2026-12-05.md) and [Master Backend Gap Register (2026-12-05)](master-backend-gap-register-2026-12-05.md) for detailed evidence and acceptance boundaries.

## 4. Documentation reconciliation policy

- Current source at the exact mainline checkpoint is the implementation source of truth. Historical docs are not proof of current behavior.
- Dated audit snapshots remain immutable unless a factual error is demonstrated. Supersede them with a newer checkpoint and update active indexes/entry points.
- Do not mark a work package complete because a class, schema table, mocked HTTP test or PR exists. Completion requires the relevant end-to-end acceptance evidence merged to main.
- Keep the current Stage 16 tracker, source/test audit, master gap register, runtime boundary and API reference aligned to the same baseline.
- Preserve product/security decision gates; do not invent cancellation, reversal, costing, partial-dispatch, tenant MFA or platform bootstrap semantics.

## 5. Explicit non-claims

This reconciliation does not certify a deployed production database, actual secret values, first Platform Owner existence, external monitoring, live MySQL topology, every runtime mapping, or every possible concurrency path. The repository audit remains active; Stage 16 is not complete and the WMS backend is not declared production-ready.
