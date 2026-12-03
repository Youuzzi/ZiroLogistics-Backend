# Backend Documentation Reconciliation — 2026-12-04

**Repository:** `Youuzzi/ZiroLogistics-Backend`
**Mainline checkpoint:** `9bbbfb30ba98a71d8d54ce885aac2b08f67af543`
**Review date:** 2026-12-04
**Scope:** Repository-wide Markdown inventory, current runtime/migration/controller/test counts, authoritative documentation pointers, and known documentation drift.
**Status:** Initial full-repository inventory and source-backed reconciliation. This is not a claim that every historical design statement or every endpoint has been revalidated line by line.

## 1. Executive result

The repository contains **128 Markdown files** across the root README and `docs/`. The current source tree contains:

- **37** WMS Flyway migrations (`V1`–`V37`).
- **21** production Java controller files.
- **145** controller mapping annotations, as recorded by the CAP-010 method-level source inventory. This is not a Spring runtime mapping dump.
- **170** Java test source files.
- Tenant WMS API prefix: `/api/wms/v1`.
- Transitional platform API prefix: `/api/platform/v1`; platform JWT remains disabled by default.

The repository is actively being hardened and is **not production-ready**. A package, endpoint, migration, passing test, or merged test-only PR does not establish complete workflow or production readiness.

The documentation is a mix of canonical contracts, architecture/design documents, dated audits, historical snapshots, operational instructions, and test references. These types must not be treated as interchangeable.



### 1.1 Local Compose port boundary

The checked-in `compose.yml` maps MySQL host port `3309` to container port `3306` and WMS API host port `8081` to container port `8080`. A WMS process launched directly from the host must use `jdbc:mysql://localhost:3309/zirologistics_wms`; the Compose backend container must use `jdbc:mysql://mysql:3306/zirologistics_wms`. The root README and runtime boundary examples are corrected to use the host port. Do not copy the host URL into the backend container configuration.

## 2. Mainline implementation checkpoint

### 2.1 Recent merged evidence

| PR | Mainline evidence | Boundary |
|---|---|---|
| #524 | Tenant MFA enrollment orchestration foundation | Opt-in foundation; not end-to-end MFA or C1 enforcement |
| #525 | Replenishment mutation HTTP boundary evidence | Route/authentication evidence only; not all replenishment authorization or workflow completion |
| #531 | Platform login-throttle persistence foundation | Opt-in persistence foundation; not platform login HTTP composition or production activation |
| #532 | Authenticated operational-summary permission-denial HTTP evidence | Mocked service boundary; persisted permission and tenant SQL evidence remain separate |
| #533 | Authenticated direct inventory-post and outbound-allocation HTTP boundary evidence | Narrow HTTP principal/command forwarding and 403 mapping evidence |
| #534 | Stage 16 tracker reconciliation | Documentation-only; merged as this checkpoint's commit |

### 2.2 Open work that must not be counted as mainline

- **PR #530** remains open at the checkpoint. It adds HTTP boundary evidence for picking confirmation, putaway confirmation, shipping commit, and inventory-adjustment posting. OSV, CodeQL, and authenticated DAST passed on the inspected prior head; the Backend CI full regression/package run was subsequently cancelled before completion. The branch must be synchronized with current main and the full required checks rerun. Its branch base had become stale after subsequent mainline updates. Do not count its tests as merged until the branch is synchronized, required checks pass, and the exact head is merged.
- No capability or CAP priority is marked complete solely by this documentation reconciliation.

## 3. Current capability and architecture boundaries

### 3.1 Operational WMS modules

The runtime has source/controller families for warehouse/master data, inventory, adjustment, receiving, putaway, outbound shipment, picking, packing, shipping, inter-warehouse transfer, stock count, replenishment, and operational reporting.

This is an implementation inventory, not a claim that all lifecycle commands exist. Known incomplete or decision-dependent workflow areas include reservation release/reversal; receipt continuation/correction/reversal; putaway cancellation/rework; short-pick and allocation compensation; shipment cancellation and partial dispatch; post-dispatch transfer correction; count/adjustment reopening or reversal; and the exact stock basis for MIN_MAX replenishment.

Do not add compensation commands until their state transitions, serial/lot effects, reservation reconciliation, ledger movements, audit behavior, and idempotency contract are explicit.

### 3.2 Inventory integrity

The current source/test evidence includes MySQL-backed coverage for multiple tenant-reference rejections, inventory posting rollback, request idempotency, serial operations, selected concurrency/deadlock cases, putaway/picking/packing/shipping flows, transfer partial dispatch/receipt, stock count/adjustment, and replenishment.

Remaining evidence work includes full balance/projection-to-ledger reconciliation, complete movement/status matrices, all reservation lifecycle race paths, serial state transitions across all workflows, every critical audit-failure rollback, and comprehensive route-to-query/HTTP verification.

### 3.3 Tenant security and authorization

Tenant security has a substantial foundation: authenticated tenant principals, persisted membership/role/permission resolution, tenant-scoped queries, security-chain separation, invitation/identity controls, and selected MySQL A/B tests.

Still open are comprehensive route → principal → permission → service → SQL → audit → negative-test traceability, full nested/bulk public-ID coverage, async/worker tenant identity, C1 action-time fresh-MFA proof consumption, remaining HTTP permission matrices, and selected actor-identity/SoD policy decisions.

`WMS_INVENTORY_POST` remains intentionally excluded from normal assignable role templates. Do not weaken Owner, SoD, or permission boundaries as a documentation cleanup.

### 3.4 Tenant MFA

Tenant MFA now has enrollment and persistence foundations, factor encryption, reauthentication and recovery-code persistence, TOTP/replay primitives, and step-up purpose/proof persistence foundations. It is **not end-to-end complete**: challenge orchestration, factor verification/activation/recovery flows, one-time proof issuance and transactional consumption by protected business actions, complete HTTP surfaces, and operational key management remain open. Tenant MFA remains disabled by default.

### 3.5 Platform Administration / Central Platform

The WMS runtime has a separate platform operator/role/permission persistence model, dedicated platform security/JWT foundations, permission evaluator, operator-role and tenant-lifecycle governance, support-grant governance, bounded management/read routes, and a platform login-throttle persistence foundation.

Still incomplete: platform login HTTP composition, full MFA/recovery/step-up, complete six-role permission matrix, controlled first-owner provisioning, complete operator lifecycle, broad support-grant consumers, Central Identity, Central Platform console, and cross-product adapters. Platform JWT remains disabled by default. No real Platform Owner/operator credentials are created by this reconciliation.

Only `TENANT_METADATA_READ` has a verified production support-grant consumer. A grant's existence does not create general tenant impersonation or support access.

### 3.6 Reporting

The implemented WMS reporting surface includes the read-only tenant operational summary with seven workflow status aggregates and tenant-scoped inventory position. A broad report catalogue, historical date-window reporting, report-specific filters, pagination/export, scheduled delivery, saved reports, and analytical warehouse are not established in the inspected package. Their scope requires product prioritization.

### 3.7 API and temporal contracts

The CAP-010 source audit records 21 controller files and 145 mapping annotations. The public API reference remains compatibility-oriented, not a complete endpoint-by-endpoint method/path/DTO/permission/response/error contract. Pagination shapes remain heterogeneous. Runtime mapping registration, full response/error matrix, query performance, full optimistic-version coverage, and compatibility policy remain incomplete.

Scheduling fields using timezone-free `LocalDateTime` and MySQL `DATETIME(6)` still need an explicit tenant timezone/DST interpretation. Do not silently reinterpret them as UTC instants.

### 3.8 Worker and operations

The bounded source audit identifies one production scheduled WMS worker: the opt-in identity email outbox delivery worker. Its MySQL claim/lease/retry/dead-letter and attempt fencing have integration evidence. It is not a warehouse command scheduler.

Worker-specific monitoring/alerts, runbook, provider delivery reconciliation, at-least-once duplicate handling, clock/lease behavior under stalls, graceful shutdown/drain, deployment topology, secret/key rotation evidence, backup/restore, disaster recovery, and performance/SLO baselines remain open.

## 4. Confirmed documentation drift corrected in this PR

| Document | Drift | Correction |
|---|---|---|
| Root `README.md` | Migration range V1–V35, stale November checkpoint and PR list | Updated to V1–V37, 2026-12-04 mainline checkpoint, current merged evidence and open PR #530 boundary |
| `docs/README.md` | November handoff and 2026-11-30 reconciliation described as current | Reclassified as historical checkpoints and added this current reconciliation as the live source-status entry |
| `docs/api/wms-api-v1-reference.md` | Checkpoint date 2026-11-27 | Updated source inventory checkpoint and explicit PR/mainline evidence boundary |
| `docs/runtime/wms-runtime-boundary.md` | Migration range V1–V35 and next migration V36; host URL used port 3306 | Updated to V1–V37 and next additive migration V38; host URL uses port 3309 |
| `docs/deployment/wms-local-docker-deployment.md` | Incorrectly stated MySQL was not published to host | Corrected host/container mappings: MySQL 3309:3306 and API 8081:8080 |

Other dated audit files retain their original dates because those dates identify the evidence checkpoint. Their findings must be revalidated against current main before implementation or closure.

### 4.1 Additional files reconciled in this PR

The same pass updates 42 additional documents. These changes preserve historical design/evidence boundaries while correcting live references, adding post-audit evidence, or redirecting readers to the current source of truth.

**Architecture, platform and product-boundary references**
- `docs/architecture/backend-api-architecture.md`
- `docs/architecture/business-workflows-and-reporting.md`
- `docs/architecture/integration-checklist.md`
- `docs/architecture/inventory-control-architecture.md`
- `docs/architecture/permission-risk-registry.md`
- `docs/architecture/platform-administration-and-operations.md`
- `docs/architecture/platform-administration-implementation-plan.md`
- `docs/architecture/platform-authentication-contract.md`
- `docs/architecture/platform-authorization-contract.md`
- `docs/architecture/pos-wms-integration-readiness-architecture-plan.md`
- `docs/architecture/transaction-concurrency-and-integrity.md`
- `docs/architecture/wms-engineering-principles-and-quality-gates.md`
- `docs/architecture/wms-flyway-mysql-84-compatibility.md`
- `docs/architecture/wms-identity-action-token-v3-schema-design.md`
- `docs/architecture/wms-inventory-posting-core-design.md`
- `docs/architecture/wms-password-provisioning-architecture.md`
- `docs/architecture/wms-tenant-organization-management.md`
- `docs/architecture/wms-v1-schema-implementation-baseline.md`
- `docs/architecture/zirocraft-central-platform-integration-architecture.md`

**Capability, security and historical-audit reconciliation**
- `docs/audits/backend-architecture-and-documentation-audit.md`
- `docs/audits/backend-capability-audit.md`
- `docs/audits/backend-structural-audit-legacy-disposition.md`
- `docs/audits/cap001-009-remediation-reconciliation-2026-12-02.md`
- `docs/audits/cap002-c1-high-risk-action-method-traces-2026-12-03.md`
- `docs/audits/cap002-permission-action-crosswalk-2026-12-03.md`
- `docs/audits/mainline-source-documentation-reconciliation-2026-11-30.md`
- `docs/audits/platform-support-grant-consumer-gap-2026-11-28.md`
- `docs/audits/security-qa-closure-criteria.md`
- `docs/audits/stage16-mfa-support-platform-audit-2026-11-30.md`
- `docs/audits/temporal-field-and-worker-inventory.md`
- `docs/audits/tenant-isolation-route-to-query-verification-plan.md`
- `docs/audits/tenant-role-permission-current-state.md`
- `docs/audits/tenant-route-controller-inventory-2026-11-29.md`
- `docs/audits/wms-cap010-api-contract-audit-2026-12-02.md`
- `docs/audits/wms-central-platform-source-audit-2026-11-30.md`
- `docs/audits/wms-platform-administration-cap009-audit-2026-12-01.md`
- `docs/wms/architecture/authorization-enforcement-audit.md`

**Live roadmap, tracker, runtime, deployment and security references**
- `docs/deployment/wms-local-docker-deployment.md`
- `docs/roadmap/backend-improvement-roadmap.md`
- `docs/roadmap/stage16-master-roadmap-tracker.md`
- `docs/runtime/wms-runtime-boundary.md`
- `docs/security/tenant-isolation-and-authorization.md`
- `docs/security/tenant-mfa-and-step-up-authentication-contract.md`

Together with the five primary entry/checkpoint files in section 4, this is **47 changed documentation files**. No source/runtime or database behavior is changed.

## 5. Documentation governance rules

1. **Canonical reference:** current product/runtime facts belong in the root README, runtime boundary, API reference, canonical architecture/security contracts, and Stage 16 tracker.
2. **Dated evidence:** audits retain the source checkpoint, scope, files/tests inspected, and limitations. Do not silently rewrite historical evidence to appear current.
3. **Supersession:** when a newer audit replaces a checkpoint, add a link from the index and mark the older record historical; preserve it for provenance.
4. **Implementation vs target:** every design/contract must distinguish `IMPLEMENTED`, `PARTIAL`, `DOCUMENTED ONLY`, `NOT IMPLEMENTED`, `UNVERIFIED`, and `DECISION REQUIRED`.
5. **PR evidence:** open PRs and green checks on unmerged heads are not mainline behavior.
6. **Closure evidence:** mark a gap verified only after source change and correct-layer tests are merged, required checks pass, and mainline is rechecked.
7. **Migration safety:** V1–V37 are immutable; future schema changes begin at V38. Never edit or replay applied migrations.
8. **Security guardrails:** no production MFA enablement, platform JWT enablement, first-owner creation, secret changes, or permission-policy weakening through documentation-only work.
9. **Scope decisions:** receiving/outbound compensation, stock availability semantics, report catalogue, SoD, tenant timezone, and Central Platform role policy require explicit product/security decisions before implementation.
10. **No false completeness:** do not infer completeness from test counts, source file counts, controller counts, or number of merged PRs.

## 6. Repository-wide Markdown inventory

The inventory below enumerates every Markdown file present in the source tree at this checkpoint. Inventory is complete for paths; it does not imply every historical paragraph has been line-by-line revalidated. Files in dated audit/history folders should remain immutable evidence snapshots unless a factual error is proven; active canonical references and links should be updated when their content is superseded.

**Inventory by location:** root 1; `docs/api` 4; `docs/architecture` 51; `docs/audits` 55; `docs/deployment` 1; `docs/project` 1; `docs/roadmap` 2; `docs/runtime` 1; `docs/security` 9; `docs/testing` 1; `docs/wms` 1; plus `docs/README.md` 1. Total: 128.

### Complete path inventory

- `README.md`
- `docs/README.md`
- `docs/api/api-request-response-contract.md`
- `docs/api/http-api-semantics.md`
- `docs/api/inventory-endpoint-baseline.md`
- `docs/api/wms-api-v1-reference.md`
- `docs/architecture/backend-api-architecture.md`
- `docs/architecture/business-workflows-and-reporting.md`
- `docs/architecture/central-platform-migration-roadmap.md`
- `docs/architecture/integration-checklist.md`
- `docs/architecture/inventory-control-architecture.md`
- `docs/architecture/mysql-integer-display-width-deprecation-audit.md`
- `docs/architecture/permission-risk-registry.md`
- `docs/architecture/platform-administration-and-operations.md`
- `docs/architecture/platform-administration-implementation-plan.md`
- `docs/architecture/platform-authentication-contract.md`
- `docs/architecture/platform-authorization-contract.md`
- `docs/architecture/pos-wms-integration-readiness-architecture-plan.md`
- `docs/architecture/role-based-access-control.md`
- `docs/architecture/single-operator-activation-contract.md`
- `docs/architecture/tenant-governance-policy-resolver-contract.md`
- `docs/architecture/tenant-governance-policy-rule-contract.md`
- `docs/architecture/tenant-role-templates-and-permission-governance-policy.md`
- `docs/architecture/transaction-concurrency-and-integrity.md`
- `docs/architecture/warehouse-governance-and-separation-of-duties.md`
- `docs/architecture/wms-argon2id-benchmark-procedure.md`
- `docs/architecture/wms-argon2id-local-benchmark-evidence.md`
- `docs/architecture/wms-authentication-and-token-architecture.md`
- `docs/architecture/wms-authentication-http-api-contract.md`
- `docs/architecture/wms-authentication-readiness-audit.md`
- `docs/architecture/wms-controlled-platform-bootstrap.md`
- `docs/architecture/wms-credential-authentication-mysql-integration.md`
- `docs/architecture/wms-credential-authentication-orchestration.md`
- `docs/architecture/wms-engineering-principles-and-quality-gates.md`
- `docs/architecture/wms-engineering-references.md`
- `docs/architecture/wms-flyway-mysql-84-compatibility.md`
- `docs/architecture/wms-identity-action-token-v3-schema-design.md`
- `docs/architecture/wms-inventory-core-architecture.md`
- `docs/architecture/wms-inventory-posting-core-design.md`
- `docs/architecture/wms-login-throttle-application-service.md`
- `docs/architecture/wms-login-throttle-v2-storage-schema.md`
- `docs/architecture/wms-login-throttling-design.md`
- `docs/architecture/wms-login-throttling-storage-port-and-redis-readiness.md`
- `docs/architecture/wms-password-hash-provenance-audit.md`
- `docs/architecture/wms-password-provisioning-architecture.md`
- `docs/architecture/wms-read-only-password-hash-format-inventory.md`
- `docs/architecture/wms-role-permission-management-design.md`
- `docs/architecture/wms-tenant-context-and-authorization-resolution.md`
- `docs/architecture/wms-tenant-identity-foundation.md`
- `docs/architecture/wms-tenant-organization-management.md`
- `docs/architecture/wms-throttle-key-foundation.md`
- `docs/architecture/wms-trusted-proxy-client-address-resolution.md`
- `docs/architecture/wms-unknown-user-dummy-password-verification.md`
- `docs/architecture/wms-v1-schema-implementation-baseline.md`
- `docs/architecture/wms-warehouse-master-data-design.md`
- `docs/architecture/wms-warehouse-operations-architecture.md`
- `docs/architecture/zirocraft-central-platform-integration-architecture.md`
- `docs/audits/api-and-repository-audit.md`
- `docs/audits/backend-architecture-and-documentation-audit.md`
- `docs/audits/backend-capability-audit.md`
- `docs/audits/backend-structural-audit-legacy-disposition.md`
- `docs/audits/cap-008-reporting-http-boundary-remediation.md`
- `docs/audits/cap001-009-remediation-reconciliation-2026-12-02.md`
- `docs/audits/cap002-c1-high-risk-action-method-traces-2026-12-03.md`
- `docs/audits/cap002-c1-http-boundary-remediation-2026-12-03.md`
- `docs/audits/cap002-permission-action-crosswalk-2026-12-03.md`
- `docs/audits/cap002-permission-risk-enforcement-map-2026-12-03.md`
- `docs/audits/cap002-tenant-isolation-evidence-follow-up-2026-12-03.md`
- `docs/audits/cross-tenant-verification.md`
- `docs/audits/custom-role-delegation-audit.md`
- `docs/audits/documentation-content-audit-2026-11-27.md`
- `docs/audits/dynamic-security-testing-plan.md`
- `docs/audits/inventory-master-data-route-query-trace-2026-11-29.md`
- `docs/audits/inventory-master-data-tenant-isolation-follow-up-2026-11-30.md`
- `docs/audits/mainline-source-documentation-reconciliation-2026-11-30.md`
- `docs/audits/outbound-tenant-isolation-review-2026-11-27.md`
- `docs/audits/platform-api-error-boundary-follow-up-2026-11-30.md`
- `docs/audits/platform-control-plane-review-2026-11-27.md`
- `docs/audits/platform-http-api-readiness-2026-11-28.md`
- `docs/audits/platform-support-grant-consumer-gap-2026-11-28.md`
- `docs/audits/route-boundary-review.md`
- `docs/audits/security-coverage-inventory-2026-11-27.md`
- `docs/audits/security-qa-baseline.md`
- `docs/audits/security-qa-closure-criteria.md`
- `docs/audits/security-qa-evidence-history-2026-11-23.md`
- `docs/audits/security-qa-initial-baseline-history-2026-11-20.md`
- `docs/audits/security-verification.md`
- `docs/audits/separation-of-duties-current-state-audit.md`
- `docs/audits/single-operator-role-assignment-gap-audit.md`
- `docs/audits/stage16-api-operations-audit-2026-11-30.md`
- `docs/audits/stage16-mfa-support-platform-audit-2026-11-30.md`
- `docs/audits/stage16-parallel-lanes-audit-2026-11-29.md`
- `docs/audits/temporal-consistency-implementation-plan.md`
- `docs/audits/temporal-field-and-worker-inventory.md`
- `docs/audits/tenant-isolation-review-2-2026-11-27.md`
- `docs/audits/tenant-isolation-review-2026-11-27.md`
- `docs/audits/tenant-isolation-route-to-query-verification-plan.md`
- `docs/audits/tenant-isolation-wave2-execution-scope.md`
- `docs/audits/tenant-locale-and-temporal-data-policy-audit.md`
- `docs/audits/tenant-rbac-permission-catalogue-audit.md`
- `docs/audits/tenant-role-permission-current-state.md`
- `docs/audits/tenant-route-controller-inventory-2026-11-29.md`
- `docs/audits/v1-compatibility-integration-audit.md`
- `docs/audits/wms-cap010-api-contract-audit-2026-12-02.md`
- `docs/audits/wms-cap010-auth-lifecycle-http-follow-up-2026-12-03.md`
- `docs/audits/wms-cap010-password-change-http-follow-up-2026-12-03.md`
- `docs/audits/wms-cap011-worker-operations-audit-2026-12-02.md`
- `docs/audits/wms-central-platform-source-audit-2026-11-30.md`
- `docs/audits/wms-identity-temporal-lifecycle-audit.md`
- `docs/audits/wms-platform-administration-cap009-audit-2026-12-01.md`
- `docs/audits/wms-v1-backend-repository-audit.md`
- `docs/audits/wms-v1-collection-pagination-audit-2026-11-28.md`
- `docs/deployment/wms-local-docker-deployment.md`
- `docs/project/backend-maintenance-handoff-2026-11-27.md`
- `docs/roadmap/backend-improvement-roadmap.md`
- `docs/roadmap/stage16-master-roadmap-tracker.md`
- `docs/runtime/wms-runtime-boundary.md`
- `docs/security/central-platform-product-adapter-contract.md`
- `docs/security/dependency-vulnerability-triage-2026-11-21.md`
- `docs/security/platform-http-api-v1-contract.md`
- `docs/security/stage16-receiving-outbound-route-boundary-audit.md`
- `docs/security/tenant-isolation-and-authorization.md`
- `docs/security/tenant-mfa-and-step-up-authentication-contract.md`
- `docs/security/tenant-mfa-reauthentication-grant-storage.md`
- `docs/security/tenant-mfa-reauthentication-service.md`
- `docs/security/v1-tenant-permission-command-boundary.md`
- `docs/testing/v1-controller-http-contract-matrix.md`
- `docs/wms/architecture/authorization-enforcement-audit.md`

## 7. Reconciliation sequence

1. Complete this top-level status/index refresh and merge only after documentation validation and required CI/security checks.
2. Reconcile canonical API/runtime/roadmap/security/architecture documents against the current source and tests; keep historical audit snapshots clearly labelled.
3. Review each dated audit for findings already superseded by later PRs and link its successor without erasing historical evidence.
4. Reconcile database/migration documentation, environment variables, Docker/CI workflows and test-plan references.
5. Build one deduplicated, ID-based gap register from CAP-001 onward; separate feature gaps, verification gaps, design decisions, documentation drift and accepted deferrals.
6. Only after the documentation baseline is consistent, agree the next implementation priorities.

## 8. Verification and limitations

This checkpoint used the GitHub mainline tree, migration filenames, production controller file inventory, test-source file inventory, current README/runtime/API/tracker/audit documents, and the latest inspected PR/CI state. The mapping count is sourced from the CAP-010 audit's method-level inspection; it is not a runtime `RequestMappingHandlerMapping` dump. The 170 test count is Java test source files, not test methods or passed test cases.

PR #530 remains open; its previous Backend CI run is cancelled and it must be synchronized with current main before rerunning the required checks. Recheck its exact head and checks before merging or changing the live tracker.
