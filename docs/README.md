# Backend Documentation

Documentation is organized by purpose: current reference, architecture/design, audits/evidence, runtime/deployment, security, testing, and historical material.

## Current entry points
- [Backend documentation reconciliation (2026-12-05)](audits/backend-documentation-reconciliation-2026-12-05.md) — current source-backed checkpoint, mainline evidence and documentation reconciliation; supersedes the 2026-12-04 snapshot for live status.
- [Backend source and test audit (2026-12-05)](audits/backend-source-test-audit-2026-12-05.md) — source-first review of production Java, test Java, migrations, API maturity and current gaps.
- [Backend maintenance handoff](project/backend-maintenance-handoff-2026-11-27.md) — historical 2026-11-27 continuation snapshot; use the current reconciliation and Stage 16 tracker for live status.
- [Backend improvement roadmap](roadmap/backend-improvement-roadmap.md) — prioritized backend security and operational follow-up; frontend foundation may proceed with synthetic data while real-account integration remains gated.
- [Historical documentation content audit](audits/documentation-content-audit-2026-11-27.md) — naming/title/content cleanup snapshot at its original source checkpoint.
- [Runtime boundary](runtime/wms-runtime-boundary.md) — application runtime, database target, migration safety, configuration.
- [Local Docker deployment](deployment/wms-local-docker-deployment.md) — isolated local compose workflow.
- [Controlled platform bootstrap](architecture/wms-controlled-platform-bootstrap.md) — bootstrap constraints and behavior.
- [Tenant MFA contract](security/tenant-mfa-and-step-up-authentication-contract.md) — persistence foundations and incomplete orchestration.
- [Tenant isolation and authorization](security/tenant-isolation-and-authorization.md) — current partial-verification baseline and authorization principles.
- [WMS Central Platform source audit](audits/wms-central-platform-source-audit-2026-11-30.md) — historical 2026-11-30 source checkpoint; post-audit login-throttle changes are recorded in the CAP-009 audit addendum.
- [Mainline source-to-documentation reconciliation](audits/mainline-source-documentation-reconciliation-2026-11-30.md) — historical 2026-11-30 checkpoint, superseded for live status by the 2026-12-04 reconciliation.
- [Stage 16 master tracker](roadmap/stage16-master-roadmap-tracker.md) — current merged evidence, priority status and acceptance gates.
- [Tenant route/controller inventory](audits/tenant-route-controller-inventory-2026-11-29.md) — historical 2026-11-29 inventory; use CAP-010 for the newer 21-controller/145-mapping source trace.

## Current capability and security audits
- [Master backend gap register (CAP-001–012)](audits/master-backend-gap-register-2026-12-05.md) — current 42-item register distinguishing confirmed gaps, verification gaps, decision gates and the separate SaaS program; the 2026-12-04 file is retained as a historical checkpoint.
- [Backend capability audit](audits/backend-capability-audit.md) — source inventory and detailed CAP-001–008 evidence.
- [CAP-002 permission/action crosswalk](audits/cap002-permission-action-crosswalk-2026-12-03.md) and [C1 action traces](audits/cap002-c1-high-risk-action-method-traces-2026-12-03.md) — current permission-risk and privileged-action evidence.
- [CAP-009 Platform Administration audit](audits/wms-platform-administration-cap009-audit-2026-12-01.md) — source checkpoint plus PR #531 login-throttle addendum.
- [CAP-008 reporting boundary remediation](audits/cap-008-reporting-http-boundary-remediation.md) — reporting HTTP and MySQL tenant-isolation evidence, including the seven workflow status aggregates.
- [CAP-010 API contract audit](audits/wms-cap010-api-contract-audit-2026-12-02.md) — 21-controller source trace and API contract gaps.
- [CAP-011 worker operations audit](audits/wms-cap011-worker-operations-audit-2026-12-02.md) — worker, retry, lease and operations evidence.

## API references
- [WMS API v1 reference](api/wms-api-v1-reference.md)
- [Inventory endpoint baseline](api/inventory-endpoint-baseline.md)
- [HTTP API semantics](api/http-api-semantics.md)
- [API request/response contract](api/api-request-response-contract.md)

## Architecture and design
Architecture references cover identity, tenant context, authorization, role governance, warehouse operations, inventory posting, concurrency, and platform administration. The directory includes implemented references, contracts, designs, and plans; read each document's status and checkpoint before treating it as current behavior.

## Audits and verification
- [Historical security and QA baseline](audits/security-qa-baseline.md)
- [Historical Security and QA verification snapshot](audits/security-qa-closure-criteria.md) — 2026-11-30 checkpoint; use the Stage 16 tracker and 2026-12-05 reconciliation for live status.
- [Historical QA closure evidence archive](audits/security-qa-evidence-history-2026-11-23.md) — detailed PR/CI/artifact evidence retained for provenance; not current status.
- [Historical QA/security baseline archive](audits/security-qa-initial-baseline-history-2026-11-20.md) — original test inventory and staged QA plan retained as a dated snapshot.
- [Historical platform control-plane review](audits/platform-control-plane-review-2026-11-27.md)
- [Tenant isolation review](audits/tenant-isolation-review-2026-11-27.md)
- [Outbound tenant-isolation review](audits/outbound-tenant-isolation-review-2026-11-27.md)
- [Historical security coverage inventory](audits/security-coverage-inventory-2026-11-27.md)
- [Historical documentation content audit](audits/documentation-content-audit-2026-11-27.md)

Audits are dated and scoped evidence, not certifications or claims that every code path was reviewed.

## Database and testing
- [WMS Maturity and Adversarial Test Suite](testing/wms-maturity-and-adversarial-test-suite.md) — focused adversarial regression profile, evidence boundaries, gap classification and expansion order.
- `database/source/` contains historical schema reference material, not executable migrations.
- `testing/` contains HTTP contract and regression test references.
- WMS Flyway migrations are in `src/main/resources/db/wms-migration`; applied migrations are immutable.

## Naming convention
All Markdown document filenames now use descriptive lowercase kebab-case, except conventional `README.md` files. Document titles have also been normalized to describe their subject rather than a delivery stage or work package. Historical stage/work-package identifiers may remain in body text where they preserve evidence provenance, but they are not used as active filenames or document titles.

## Canonical documentation ownership

Use these documents as the primary reference for each subject. Supporting audits and historical designs provide evidence or rationale; they do not override the current canonical contract.

| Subject | Primary reference | Supporting material |
|---|---|---|
| Product/runtime overview | [Backend README](../README.md) and [Runtime Boundary](runtime/wms-runtime-boundary.md) | [Local Docker Deployment](deployment/wms-local-docker-deployment.md) |
| WMS v1 API behavior | [WMS API v1 Reference](api/wms-api-v1-reference.md) | [HTTP Semantics](api/http-api-semantics.md), [Request/Response Contract](api/api-request-response-contract.md), [Endpoint Inventory](api/inventory-endpoint-baseline.md) |
| Tenant authentication HTTP contract | [Authentication HTTP API Contract](architecture/wms-authentication-http-api-contract.md) | [Authentication and Token Architecture](architecture/wms-authentication-and-token-architecture.md) is historical architecture context |
| Tenant identity and lifecycle | [Tenant Identity Foundation](architecture/wms-tenant-identity-foundation.md) | [Tenant Organization Management](architecture/wms-tenant-organization-management.md), [Controlled Bootstrap](architecture/wms-controlled-platform-bootstrap.md) |
| Tenant roles and permissions | [Tenant Role Templates and Permission Governance](architecture/tenant-role-templates-and-permission-governance-policy.md) | [Role-Based Access Control](architecture/role-based-access-control.md), [Role Management Design](architecture/wms-role-permission-management-design.md), dated RBAC audits |
| Platform administration | [Platform Administration and Operations](architecture/platform-administration-and-operations.md) | [CAP-009 Platform Administration audit](audits/wms-platform-administration-cap009-audit-2026-12-01.md), [Platform HTTP API v1 Contract](security/platform-http-api-v1-contract.md), [Platform Authentication Contract](architecture/platform-authentication-contract.md), [Platform Authorization Contract](architecture/platform-authorization-contract.md); the 2026-11-30 Central Platform source audit is a historical checkpoint |
| Tenant isolation | [Tenant Isolation and Authorization](security/tenant-isolation-and-authorization.md) | [Route-to-Query Verification Plan](audits/tenant-isolation-route-to-query-verification-plan.md), dated source-review slices |
| Tenant MFA | [Tenant MFA and Step-Up Authentication Contract](security/tenant-mfa-and-step-up-authentication-contract.md) | MFA persistence and test evidence referenced by that contract |
| Warehouse and inventory | [Warehouse Operations Architecture](architecture/wms-warehouse-operations-architecture.md) | [Warehouse Master Data](architecture/wms-warehouse-master-data-design.md), [Inventory Core](architecture/wms-inventory-core-architecture.md), [Inventory Posting](architecture/wms-inventory-posting-core-design.md), [Inventory Control](architecture/inventory-control-architecture.md) |
| Locale and temporal behavior | [Tenant Locale and Temporal Data Policy Audit](audits/tenant-locale-and-temporal-data-policy-audit.md) | [Temporal Field and Worker Inventory](audits/temporal-field-and-worker-inventory.md), [Temporal Consistency Plan](audits/temporal-consistency-implementation-plan.md) |
| Security and QA status | [Stage 16 master tracker](roadmap/stage16-master-roadmap-tracker.md) and [Backend Documentation Reconciliation](audits/backend-documentation-reconciliation-2026-12-05.md) | Historical QA baseline/closure snapshots, focused security reviews, coverage inventories, and DAST plan |
| Database compatibility | [Runtime Boundary](runtime/wms-runtime-boundary.md) | [WMS V1 Schema Baseline](architecture/wms-v1-schema-implementation-baseline.md), [Flyway/MySQL Compatibility](architecture/wms-flyway-mysql-84-compatibility.md), migration-specific audits |
| Backend continuation | [Backend Documentation Reconciliation](audits/backend-documentation-reconciliation-2026-12-05.md), [Backend Source and Test Audit](audits/backend-source-test-audit-2026-12-05.md), [Master Backend Gap Register](audits/master-backend-gap-register-2026-12-05.md), [Stage 16 Tracker](roadmap/stage16-master-roadmap-tracker.md), and [Backend Improvement Roadmap](roadmap/backend-improvement-roadmap.md) | Historical handoff snapshots and dated documentation audits |
