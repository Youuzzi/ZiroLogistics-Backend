# Backend Capability Audit — Initial Baseline

**Initial detailed audit checkpoint:** 2026-12-01
**Inventory refreshed:** 2026-12-05 against main `02f3f73523d960c1cf781d82b9873140d627241c`
**Repository:** `Youuzzi/ZiroLogistics-Backend`
**Branch:** `main` at audit start
**Scope:** WMS backend source, migrations, tests and current architecture documents.
**Status:** Initial inventory complete; business-workflow and endpoint-by-endpoint audit is IN PROGRESS.

## 1. Purpose and rules

This audit separates four different questions that must not be collapsed into a single "implemented" label:

1. **Feature existence:** does source code expose a domain capability or workflow?
2. **Functional completeness:** are the expected business states, transitions, validations, exception paths and integrations implemented?
3. **Security and data correctness:** are tenant scope, persisted permissions, transaction boundaries, concurrency and audit behavior enforced?
4. **Verification:** do tests exercise the relevant behavior at the correct layer, and is the evidence current on main?

A controller, service, migration, test class, or green PR alone does not prove a complete business capability.

### Status vocabulary

- **IMPLEMENTED BASELINE** — source contains a recognizable implementation surface; full workflow completeness is not implied.
- **PARTIAL** — a known part of the capability is missing or incomplete.
- **NOT IMPLEMENTED** — current source/audit explicitly establishes that the capability is absent.
- **UNVERIFIED** — evidence is insufficient to make a reliable feature-completeness claim.
- **IN PROGRESS** — detailed audit or implementation is actively underway.
- **COMPLETE** — reserved for a capability whose approved business scope, security, integration, operational behavior, documentation and verification criteria are all satisfied.

Do not calculate a completion percentage from Java file counts or test file counts. Percentages will be published only after defining weighted capability acceptance criteria.

## 2. Repository inventory at checkpoint

The GitHub recursive tree for main was inspected at audit start:

| Artifact | Count |
|---|---:|
| Production Java files | 231 |
| Java test files | 170 |
| WMS Flyway migrations | 37 (V1–V37) |
| Files under docs | 132 |
| Markdown files under docs | 130 |
| Total repository blobs | 593 (inventory only; not a capability metric) |

These are structural inventory counts only. They do not measure code quality, test coverage, or functional completeness. Tests for a domain may be located in shared security, migration, outbound, or integration packages rather than a same-named directory.

## 3. Initial capability register

This is an evidence-led first pass from the current source inventory, the WMS API reference, the Stage 16 tracker, and the 2026-11-30 Central Platform source audit. It is deliberately conservative. Each WMS operational domain below has an implementation surface, but its complete business workflow is not yet certified.

| Domain / capability | Initial status | Source surface / evidence | Known gap or next audit question |
|---|---|---|---|
| Runtime and configuration | IMPLEMENTED BASELINE | `WmsRuntimeApplication`, WMS properties, Docker/runtime documentation | Verify deployment profiles, secrets, readiness/liveness, migrations and operational defaults |
| User identity and tenant membership | IMPLEMENTED BASELINE | `identity`, tenant membership persistence, authentication services | Complete lifecycle review for verification, reset, revocation, disabled users, session/token invalidation and delivery operations |
| Authentication and JWT | IMPLEMENTED BASELINE | `security/authentication`, JWT services and security configuration | Verify all enabled/disabled runtime configurations, token lifecycle, key rotation and HTTP error behavior |
| Tenant MFA | PARTIAL | TOTP, factor lifecycle, replay, reauthentication, recovery persistence and step-up proof storage exist | Enrollment/confirmation/revocation orchestration, recovery user flow, proof orchestration/consumption, HTTP endpoints and privileged-service enforcement |
| Tenant lifecycle and profile | IMPLEMENTED BASELINE | `tenancy`, profile/lifecycle services, locale policy and command runners | Verify complete lifecycle state machine, provisioning consistency, actor identity and all supported transitions |
| Invitations and membership acceptance | IMPLEMENTED BASELINE | Invitation issue/acceptance services and HTTP boundary tests | Review resend/expiry/revocation, duplicate identity, race conditions, email delivery and complete endpoint matrix |
| Tenant RBAC and permission governance | PARTIAL | Membership access, role management, permission policy/risk registry and migrations; 13 immutable operational role templates plus a separate TENANT_OWNER role | Current catalogue/delegation allowlist exposes 20 codes; operational templates provide workflow permissions, but custom roles cannot combine most workflow execution/commit permissions. Verify SoD enforcement and role assignment ergonomics; see the existing RBAC and single-operator audits |
| Warehouse and location master data | IMPLEMENTED BASELINE | `warehouse` services/controllers and V10 schema | Review complete CRUD/status/parent hierarchy, capacity/constraints, warehouse lifecycle and all list/detail/query contracts |
| Item/category/UOM master data | IMPLEMENTED BASELINE | `inventory` master-data service/controller and V11 schema | Review item lifecycle, category hierarchy, UOM precision/conversion, identifiers/barcodes, duplicate rules and bulk behavior |
| Inventory query, reservation and posting | PARTIAL | Dedicated posting boundary, balance/ledger query, reservation and serial lifecycle services; V11/V12 schema | Reservation service exposes reserve and consume but no release/reversal operation. Audit cancellation/compensation, allocation reconciliation, valuation/costing scope, negative-stock policy and concurrency |
| Inbound receiving | IMPLEMENTED BASELINE | Inbound receiving service/controller and V13 permission/schema | Service surface currently exposes list/get/create/add-line/post; no receipt edit/cancel command was found. Audit partial/over-receipt, discrepancy, lot/serial capture and reversal requirements |
| Putaway | IMPLEMENTED BASELINE | Putaway service/controller and V14 permission/schema | Service surface currently exposes create/ready/assign/start/confirm; no cancel/reopen/reversal command was found. Audit task generation, location recommendation, partial putaway and stock movement invariants |
| Outbound shipment | IMPLEMENTED BASELINE | Outbound shipment service/controller and V15 schema | Service surface currently exposes list/get/create/add-line/allocate/release; schema includes CANCELLED but no cancel command/route was found. Audit partial allocation, backorder, reservation release and shipping handoff |
| Picking | IMPLEMENTED BASELINE | Picking service/controller and V16 permission/schema | Service surface currently exposes create/assign/start/confirm; no cancel/reassign/reopen command was found. Audit wave/batch, short pick, substitutions, partial confirmation and concurrency |
| Packing | IMPLEMENTED BASELINE | Packing service/controller and V17 schema | Service surface currently exposes create/ready/assign/start/package/add-line/seal/complete; no cancel/unseal/reopen or package split/merge command was found. Audit multi-package rules, dimensions, validation, parent-child and bulk IDs |
| Shipping | IMPLEMENTED BASELINE | Shipping service/controller and V18 permission/schema | Reviewed service surface exposes list/get/ship only. Audit tracking/label lifecycle, partial dispatch, cancellation/return handoff, carrier master data and idempotency |
| Inter-warehouse transfer | IMPLEMENTED BASELINE | Transfer service/controller and V19 schema | Audit request/approve/ship/receive lifecycle, in-transit stock, partial receipt, discrepancy, cancellation and multi-warehouse permissions |
| Stock count | IMPLEMENTED BASELINE | Stock-count service/controller and V20–V22 schema | Audit count planning, freeze/snapshot semantics, blind count, recount/review, variance posting, serial observations and concurrent stock movements |
| Inventory adjustment | IMPLEMENTED BASELINE | Adjustment service/controller and V23 permission/schema | Audit adjustment reasons/approval, positive/negative posting, allocation references, reversal, audit and separation of duties |
| Replenishment | IMPLEMENTED BASELINE | Planning/task services/controllers and V24/V25 schema | Audit rule engine, demand/min-max logic, tenant business date, task lifecycle, reservations, execution and exception handling |
| Business partner master data (supplier/customer/carrier) | PARTIAL | V1 schema has tenant-owned business_partners, roles, addresses and contacts; inbound/outbound/shipping services consume these records | No partner CRUD application service or HTTP controller exists in the inspected production source tree; workflow integration tests create partner rows directly with SQL. Add tenant-scoped partner/contact/address management or explicitly approve an external master-data ownership contract |\n| Operational reporting | PARTIAL | One application-service method and one HTTP route: operationalSummary; seven workflow status aggregates are included | No separate inventory, movement, aging/expiry, receiving, fulfillment, replenishment, productivity, valuation or export report endpoints were found. Define required report catalogue, filters, date boundaries, pagination and performance expectations |
| Platform operator identity and governance | PARTIAL | Platform operator/role/permission persistence, evaluator, role administration and migrations V29/V33–V35 | Complete policy for all six roles, login throttle adapter, authentication/MFA lifecycle, secure bootstrap and production key separation |
| Platform HTTP administration API | PARTIAL | `PlatformControlPlaneController`, read service, tenant lifecycle and support-grant services | Complete persisted-permission negative matrix, operator authentication/MFA, bootstrap, remaining governance capabilities and route-to-service evidence |
| Platform support access | PARTIAL | Grant lifecycle/evaluator and one metadata-read consumer | Only metadata-read scope has a verified production consumer; do not infer operational-data or impersonation access |
| Central Identity | NOT IMPLEMENTED | Current source audit confirms no central issuer/service | Define cross-product identity ownership and OIDC contract as a separate architecture deliverable |
| Central Platform console | NOT IMPLEMENTED | No console in this backend repository | Separate UI/product scope; backend must expose a stable, authorized platform contract |
| Cross-product product adapters/audit ingestion | NOT IMPLEMENTED | Current platform implementation is WMS-local | Define product adapter and audit ingestion contracts; do not assume WMS database is the permanent global control plane |
| SaaS plans, subscription and entitlement enforcement | NOT IMPLEMENTED | Current source audit found no functional subscription/entitlement implementation | Design entitlement independently from RBAC; define plan lifecycle, feature gates, usage model and tenant suspension semantics |
| Billing, invoices and payment processing | NOT IMPLEMENTED | Current source audit found no billing/payment implementation | Defer payment gateway; separately define billing ledger, invoices, reconciliation, tax and provider boundaries |
| API contract and OpenAPI | PARTIAL | API v1 reference inventories endpoint families and compatibility constraints | Full method/path/DTO/response/error/security contract and generated/reviewed OpenAPI are not complete |
| Pagination and collection bounds | PARTIAL | Opt-in bounded pagination exists for selected warehouse/location, item, transfer and role collections | Inventory every collection endpoint; define bounded defaults and backward-compatible pagination contracts |
| Timezone, currency and scheduling | PARTIAL | UTC persistence/session conventions and tenant-local replenishment business date exist | Classify every temporal field, unify IANA timezone/ISO-4217 validation, define DST/recurrence/worker semantics |
| Background processing | PARTIAL | Encrypted email outbox delivery worker is present | Inventory every worker/command runner, tenant identity propagation, retry/lease/idempotency, dead-letter and operational visibility |
| Observability and production operations | UNVERIFIED | Some correlation/audit mechanisms and deployment docs exist | Verify metrics, tracing, structured logs, alerting, backup/restore, disaster recovery, secret rotation and incident runbooks |
| Performance and capacity | UNVERIFIED | Selected benchmark/concurrency tests exist | Establish representative receiving/posting/picking/shipping workloads, DB contention baselines, SLOs and capacity targets |

## 4. Initial detailed findings — identity, provisioning and RBAC

The first domain review has started from current source and existing audit documents. These findings are more specific than the initial capability inventory, but they are not yet a sign-off of every identity/RBAC route.

### 4.1 Tenant role model and provisioning

- `WmsTenantPermissionPolicy` defines 13 immutable operational `SYS_*` role templates.
- Bootstrap and repeatable tenant provisioning create those 13 templates and separately create/assign `TENANT_OWNER`. A newly provisioned tenant therefore receives 14 role definitions in total, of which only the Owner role is initially assigned to the owner membership.
- The templates are policy bundles, not 13 mandatory staffing positions. Existing MySQL provisioning tests compare persisted grants with the canonical policy.
- The Tenant Owner receives a 30-code governance/read baseline; it does not receive workflow execution, inventory posting, shipment release/shipping, stock-count approval, adjustment approval/posting or replenishment reversal.
- Invitation acceptance intentionally does not auto-assign an operational role to a newly activated membership. The service comment says the tenant administrator must assign an explicitly authorized role. This is a least-privilege choice, but the onboarding workflow and UX/API contract must make the next assignment step clear.

### 4.2 Custom role delegation and single-operator functional gap

- `catalogueVisiblePermissionCodes()` and `delegablePermissionCodes()` each currently expose the same explicit 20-code set. This is distinct from the 94-entry risk registry and the complete migration-seeded permission catalogue.
- `replaceRolePermissions` requires both allowlist membership and that the acting membership already holds every requested permission. System-role permission sets are immutable through the custom-role API.
- Consequently, custom roles cannot currently receive most operational execution and commit permissions. Operational workflows are available through the predefined role templates instead.
- The existing `docs/audits/single-operator-role-assignment-gap-audit.md` records a concrete UMKM functional gap: a sole Tenant Owner cannot self-assign certain restricted C1 operational roles (inbound controller, outbound controller, shipping clerk, transfer dispatcher/receiver), and cannot recreate those grants through a custom role. This can block an otherwise legitimate one-person warehouse from completing routine operational workflows.
- The proposed auditable single-operator operating-profile activation is a design proposal, not an implemented feature. It must not be implemented by globally removing self-assignment restrictions, granting all operational permissions to Owner, or opening the custom-role allowlist. A bounded policy decision and explicit approval are required before changing this security-sensitive behavior.
- The six protected self-assignment roles are not a substitute for full action-time SoD. Inbound posting, outbound release/shipping and transfer dispatch/receive still need route/service-level actor-separation verification; stock-count/adjustment approval and replenishment reversal must retain independent controls.

### 4.3 Current positive evidence

- Persisted membership access is resolved from current user and selected membership state.
- Role operations re-resolve current persisted access, compare the principal's tenant/membership/user identity, and require dedicated permission codes.
- Role mutation locks the active tenant row, scopes role and membership lookups by tenant, applies optimistic role version checks, and writes tenant audit events in the transaction.
- Role permission replacement rejects system roles, unknown/non-delegable permissions, duplicate codes and grants the actor does not currently hold.
- Existing tests cover important unit-level authorization and provisioning invariants; the full MySQL concurrency, HTTP contract and cross-workflow SoD matrix remains open.

### 4.4 Next CAP-002 tasks

1. Review the full 94-entry permission-risk registry against every permission enforced by each controller/service command.
2. Trace identity, invitation, password reset, email verification, membership assignment and role-management HTTP routes through controller, service, persistence and error mapping.
3. Verify all 13 system-role permission templates against actual workflow commands and SoD controls.
4. Define whether the single-operator UMKM operating profile is in the approved WMS product scope; if yes, design its bounded C1 policy without weakening A1 approvals.
5. Verify tenant provisioning and invitation acceptance end-to-end, including encrypted outbox delivery, retries, expiry, resend, existing-user acceptance and post-acceptance role assignment.
6. Add MySQL evidence for RBAC mutation rollback/audit atomicity, concurrent last-owner protection and concurrent version conflicts where not already present.

## 5. Initial detailed findings — warehouse and master data

CAP-003 has started from the current controllers, application services, migrations and existing MySQL integration tests. This is a source review and focused test-evidence review, not a full end-to-end operational certification.

### 5.1 Warehouse and location capabilities present

The current `WmsWarehouseController` exposes warehouse list/create/detail/update/status and nested location list/create/detail/update/status operations.

The application service implements:
- Tenant-scoped reads and mutation authorization with separate warehouse/location permissions.
- Tenant-row locking for mutations, optimistic version checks for warehouse and location updates, and transactional tenant audit writes.
- Warehouse lifecycle states ACTIVE, INACTIVE, MAINTENANCE and CLOSED, with constrained transitions.
- Warehouse closure rejection while any on-hand or reserved stock remains.
- Hierarchical locations with parent constrained to the same tenant and warehouse; parent must be active and hierarchy cycles are rejected.
- Location type, capacity, mass/volume UOM validation, pickable/receivable flags, mixed-SKU/lot policy, and picking/putaway sequence fields.
- Location status transitions; a location with on-hand or reserved stock cannot be made unavailable.

No hard-delete operation is exposed for warehouse or location; lifecycle is status-based. This may be intentional, but retention/archive requirements and the user-facing lifecycle need confirmation.

### 5.2 Item and master-data capabilities present

The current `WmsInventoryMasterDataController` and service expose:
- Read-only global UOM catalogue, optionally filtered by dimension.
- Tenant item-category list/create/update/status with parent hierarchy and cycle checks; active categories with active children/items cannot be deactivated.
- Tenant item list/detail/create/update/status and optional bounded pagination.
- Item tracking modes NONE, LOT, SERIAL and LOT_AND_SERIAL; non-stock items cannot use lot/serial tracking.
- Base UOM and weight UOM validation; item stock-defining attributes become immutable once inventory history exists.
- Item identifier list/create/update/delete and lookup by identifier type/value; primary-identifier replacement is audited.
- Item-specific UOM conversion list/create/deactivate with positive DECIMAL(19,8)-compatible factors and same-dimension validation against the item's base UOM.
- Item lot list/create/status; tracking mode must support lots, lot date relationships are validated, and lots with on-hand/reserved stock cannot be blocked/closed.

No item/category/lot hard-delete operation is exposed; status-based lifecycle is used. The global UOM catalogue is read-only through this API. These may be deliberate controls, not defects, but lifecycle, import, and maintenance requirements should be explicitly confirmed.

### 5.3 Current collection/API limitations to resolve

- Warehouse list has a legacy fixed limit of 200; nested locations and item/category/lot lists use fixed limits (up to 500 in the inspected paths).
- Warehouse, location and item listing have opt-in bounded pagination (maximum page size 100) with legacy response compatibility. Categories, lots, UOM conversions and identifiers do not expose equivalent pagination in the inspected API.
- Item lookup exists by identifier; a general SKU/name/category/status search/filter contract was not found in the inspected controller.
- Category, lot and nested identifier/conversion collection query/filter requirements need explicit review for larger tenants.
- The current controller surface does not expose bulk import/export or batch master-data mutation. Whether these are required for the initial WMS product scope remains a product decision, not an assumed defect.

### 5.4 Verification evidence already present

- `WmsWarehouseTenantIsolationMySqlIntegrationTest` covers foreign-tenant parent rejection and location hierarchy cycle rejection.
- `WmsInventoryMasterDataTenantIsolationMySqlIntegrationTest` covers cross-tenant category/item/identifier/lot/UOM conversion rejection, lookup isolation, nested collection isolation, and tenant-scoped item pagination/counts.
- PR #469's merged runtime registry test confirms 21 inventory master-data mappings are registered and the static item lookup mapping is present. This is route-registration evidence, not proof that every mapping has a complete HTTP-to-query contract.
- These tests are useful focused evidence; they do not establish full master-data functional completeness, complete CRUD semantics, bulk behavior, search/filter contract or integration with every downstream workflow.

### 5.5 Confirmed/likely feature gaps from workflow surface inventory

1. **Business partner master data is not operationally manageable through the WMS API.** The V1 schema includes `business_partners`, `business_partner_roles`, `business_partner_addresses` and contacts, and inbound/outbound/shipping services validate and consume those records. However, the production source tree has no business-partner application service or controller. Current workflow integration tests create suppliers/customers directly with SQL. A standalone WMS needs either tenant-scoped supplier/customer/carrier management or an explicitly approved external source-of-truth and integration contract.
2. **Reporting is currently a single operational-summary capability.** `WmsOperationalReportingService` exposes only `operationalSummary`, with seven workflow status aggregates. The broader reporting domain is not implemented in the inspected service/API surface; required report types must be prioritized rather than treating the module name as broad reporting functionality.
3. **Several workflow services expose only forward-path commands.** The current public method inventory for receiving, putaway, outbound, picking, packing and shipping does not show complete correction/cancellation/reopen/return operations. For outbound specifically, the schema permits a `CANCELLED` state but no cancellation application command or HTTP route was found in the reviewed service/controller. Confirm business requirements and define safe cancellation/compensation semantics before implementation.
4. These are feature-surface findings, not an instruction to add every conceivable ERP feature. Purchase orders, sales orders, carrier integrations, labels, returns, advanced reports and batch import/export must be classified as required-now, integration-owned, or future scope with an explicit product decision.

### 5.6 Initial CAP-004 finding — inventory reservation lifecycle

The first inventory service surface review found:
- `WmsInventoryPostingService` is documented as the sole application boundary for inventory balance, ledger and serial writes. It supports controlled movement types including receipt, issue, transfer, transfer dispatch/receipt, adjustment in/out, return, damage, status change and opening balance.
- `WmsInventoryQueryService` exposes tenant-scoped balance and ledger reads with page/size parameters.
- `WmsInventoryReservationService` exposes only `reserve` and `consume`. It updates aggregate `inventory_balances.reserved_qty`; no release/reversal method is present in the inspected service.
- The outbound shipment allocation path reserves stock, while picking consumes reservations. Since the outbound service currently has no cancellation command, the product has no reviewed application path to release a reservation after an allocation is abandoned or cancelled.
- This is a concrete lifecycle capability gap to resolve before claiming reservation lifecycle completeness. The fix must reconcile shipment allocation state, serial allocation state, reserved quantity, idempotency and audit atomically; do not add a direct SQL decrement shortcut.

CAP-004 is now IN PROGRESS. The full inventory audit still needs schema-level balance/ledger invariants, movement semantics, stock-status transitions, reservation/serial reconciliation, count-freeze interaction, and MySQL concurrency/rollback evidence.

### 5.7 Next CAP-003 tasks

1. Enumerate every warehouse, location, category, item, UOM, identifier and lot route with DTO constraints and response shape.
2. Audit the V1 business-partner schema and all inbound/outbound/shipping partner lookups; define the ownership/API gap.\n3. Produce an approved WMS reporting catalogue and classify the current operational summary against it.
4. Trace every route through service methods to SQL and verify permission code, tenant predicates, parent constraints and audit behavior.
5. Review lifecycle semantics (status vs archive/delete), uniqueness scope, item category hierarchy behavior and warehouse/location operational restrictions with the product workflow.
6. Define minimum search/filter/sort/pagination and bulk import needs for SME warehouse scale.
7. Verify master-data changes are safely consumed by receiving, putaway, inventory, picking, packing and reporting, including historical immutability rules.
8. Add HTTP-level positive/negative tests where service-level MySQL evidence currently exists without a corresponding route contract.

## 6. Workflow route inventory — first pass

The following command routes were extracted from the current WMS controller source. This is a route-surface inventory, not yet an exhaustive DTO/security/SQL verification.

| Workflow | Current command surface observed | Missing/correction candidates requiring product and service verification |
|---|---|---|
| Inbound receiving | list, detail, create, add line, post | No edit/cancel/reversal route observed. Review correction before posting, partial receipt, discrepancy/over-receipt, lot/serial capture and supplier ownership |
| Putaway | list, detail, create, ready, assign, start, line confirm | No cancel/reopen route observed. Review task generation, partial confirm, destination capacity, reversals and stock movement |
| Outbound shipment | list, detail, create, add line, allocate, release | No cancel route observed; schema includes CANCELLED state. Review allocation/release reconciliation, partial allocation, backorder and reservation release |
| Picking | list, detail, create, assign, start, line confirm | No cancel/reassign/reopen route observed. Review short pick, lot/serial, partial confirm and shortage handling |
| Packing | list, detail, create session, ready, assign, start, create package, add package line, seal, complete | No cancel/unseal/reopen or package split/merge route observed. Review dimensional validation, package completeness, and shipment-line quantity reconciliation |
| Shipping | list, detail, ship | Very thin API surface. Review tracking/carrier/label data, partial dispatch, failure, cancellation/return and idempotency requirements |
| Inter-warehouse transfer | list, detail, create, release, dispatch, receive | No cancel/hold/reopen route observed. Review in-transit ledger, partial receipt, discrepancies, receive variance and compensation |
| Stock count | list, detail, create, plan, start, add line, record result, submit, review line, approve, cancel | Route surface has cancel and review/approve controls. Review count snapshot/freeze semantics, blind count/recount, concurrency and variance-to-adjustment linkage |
| Inventory adjustment | list, detail, create from stock count, manual create, submit, approve, reject, post | Review separation of duties, reason codes, duplicate/idempotency, rejection/rework and reversal after posting |
| Replenishment planning | list, detail, create/update rule, deactivate, plan | Review min/max, demand basis, rounding/UOM, tenant-local business date and duplicate task prevention |
| Replenishment execution | list, detail, create, release, assign, start, confirm, cancel, reverse confirmation | Correction to earlier broad gap: cancellation and confirmation reversal routes are present. Audit their permission, stock effect, transaction/idempotency and task-state reconciliation rather than labeling cancellation missing |
| Reporting | operational-summary only | One route/service currently exposes seven status aggregates; required report catalogue remains unverified/likely feature gap |

### 6.1 Cross-module risks to verify before implementation

- A workflow state such as `CANCELLED` in a schema does not prove that an authorized application command can reach it or release associated reservations.
- A `RETURN` movement type in inventory posting does not constitute a return workflow (authorization, inspection, disposition, restock, and links to original shipment).
- The existence of stock-count `cancel`, replenishment-task `cancel`, and replenishment-confirmation `reverse` routes means these must not be reported as missing cancellation/reversal features.
- Review forward commands as paired/compensating flows: allocation ↔ release, receipt posting ↔ adjustment/return, transfer dispatch ↔ receive/discrepancy, picking ↔ shortage, packing ↔ package correction, ship ↔ returns.
- Keep service-level MySQL tests distinct from route-level authenticated tests. A successful service test proves neither full HTTP contract nor every authorization configuration.

## 7. Confirmed product-scope gaps versus verification gaps

### Feature gaps confirmed by current source audits

1. Tenant MFA is not end-to-end: foundations exist, but user-facing orchestration and privileged-service enforcement remain incomplete.
2. Platform operator authentication/MFA and first-owner provisioning are incomplete.
3. A complete permission policy for all six platform roles is not established by the reviewed migrations/source.
4. Central Identity and Central Platform console are not implemented.
5. Cross-product adapters and central audit ingestion are not implemented.
6. SaaS entitlement/subscription and billing/payment are not implemented.
7. OpenAPI is not a complete reviewed contract.
8. Pagination is not consistently available across all collections.
9. Scheduling/timezone semantics remain incomplete for some date-time API fields.
10. The only confirmed production background worker in the reviewed source audit is email outbox delivery; broader tenant-aware workflow worker capability must not be assumed.

### Verification gaps (feature may exist, completeness not established)

1. End-to-end business state machine for each operational module.
2. Cross-module inventory effects and rollback/audit atomicity.
3. Complete permission matrix for every command/query and tenant role.
4. Route-to-service-to-query trace for every protected HTTP endpoint.
5. Bulk and nested public-ID validation.
6. Concurrency and idempotency for all state-changing operations.
7. Reporting query/filter/date-boundary coverage.
8. Worker/command-runner tenant identity and failure behavior.
9. Full HTTP serialization, error, pagination and OpenAPI contract.
10. Runtime deployment, backup/restore, monitoring and performance evidence.

## 8. Detailed audit execution plan

Audit each domain using the same checklist and record source references, endpoint list, migration/table ownership, tests, and evidence class.

### A. Business workflow
- Define actors, preconditions, states and allowed transitions.
- Enumerate happy paths, partial operations, cancellation, reversal and exception paths.
- Identify missing business rules and unresolved product decisions.
- Verify cross-module stock effects and invariants.

### B. API and application behavior
- Enumerate every controller method, HTTP method, route and request/response DTO.
- Trace each controller to application service and each service to repository/SQL.
- Record validation, error mapping, idempotency and optimistic concurrency.
- Identify unbounded collections and missing endpoint capabilities.

### C. Data model and persistence
- Map domain entities to migration tables, keys, constraints and indexes.
- Verify tenant ownership, parent-child constraints and deletion/lifecycle semantics.
- Verify decimal precision, units, temporal semantics and audit fields.
- Check transaction boundaries and rollback behavior.

### D. Authorization and tenant safety
- Map each operation to permission code and risk tier.
- Verify principal and active membership resolution.
- Test tenant/resource/parent/bulk ID scoping.
- Review worker and command-runner identity.
- Verify audit events and fail-closed behavior.

### E. Verification and operations
- Link unit, HTTP, MySQL/Testcontainers, concurrency and security evidence.
- Distinguish source-reviewed from runtime-verified behavior.
- Identify missing test cases without treating them as missing features.
- Verify deployment, observability, retry, backup/restore and recovery requirements.

## 9. Recommended audit order

1. Identity, tenant lifecycle, RBAC and provisioning — these define who can use every other capability.
2. Warehouse, location, item, category, UOM and inventory — master data and stock invariants.
3. Inbound receiving and putaway — stock entering warehouse.
4. Outbound, picking, packing and shipping — stock leaving warehouse.
5. Transfer, stock count, adjustment and replenishment — stock control and planning.
6. Reporting — read models and operational visibility.
7. Platform Administration and support access — control plane.
8. API, worker, observability, performance and release operations.
9. SaaS entitlement/subscription architecture — design separately from current WMS RBAC.

Security P0 work and active PRs continue in parallel. Audit sequencing does not authorize risky production changes, bootstrap credentials, or payment integration.

## 10. Initial work queue

| ID | Work item | Type | Priority | Status |
|---|---|---|---|---|
| CAP-001 | Establish capability register and status vocabulary | Audit/governance | P0 | IN PROGRESS |
| CAP-002 | Identity, membership, invitation and RBAC workflow audit | Feature + security | P0 | IN PROGRESS |
| CAP-003 | Warehouse and master-data functional audit | Feature | P0 | IN PROGRESS |
| CAP-004 | Inventory ledger, reservation and posting audit | Feature + integrity | P0 | IN PROGRESS |
| CAP-005 | Inbound and putaway workflow audit | Feature | P0 | NOT STARTED |
| CAP-006 | Outbound, picking, packing and shipping workflow audit | Feature | P0 | NOT STARTED |
| CAP-007 | Transfer, stock count, adjustment and replenishment audit | Feature | P0 | NOT STARTED |
| CAP-008 | Reporting capability and query audit | Feature + performance | P1 | NOT STARTED |
| CAP-009 | Platform Administration feature audit | Feature + security | P0 | IN PROGRESS |
| CAP-010 | API contract, pagination and temporal semantics audit | API | P1 | NOT STARTED |
| CAP-011 | Worker, observability and operations audit | Operations | P1 | NOT STARTED |
| CAP-012 | SaaS entitlement/subscription/billing architecture | Architecture | P2 | NOT STARTED |

## 11. Source documents and evidence boundaries

- `docs/roadmap/stage16-master-roadmap-tracker.md` — security work package and merged evidence tracker.
- `docs/roadmap/backend-improvement-roadmap.md` — security, API and operations backlog.
- `docs/api/wms-api-v1-reference.md` — current compatibility-oriented endpoint-family reference and known limitations.
- `docs/audits/wms-central-platform-source-audit-2026-11-30.md` — source-backed Platform Administration and SaaS control-plane gaps.
- `docs/audits/tenant-isolation-route-to-query-verification-plan.md` — tenant isolation audit plan.

This initial capability register is not a production-readiness declaration. Detailed domain reviews must update statuses with exact source, migration, API and test references. Keep feature completion and verification completion as separate fields in subsequent updates.


### 5.8 CAP-004 focused source and MySQL test review (2026-12-01)

**Evidence reviewed:** inventory posting boundary, reservation service, inventory query service, outbound allocation/release service, and the MySQL posting integration-test method inventory.

**Verified positive coverage in the reviewed MySQL posting suite:**
- Cross-tenant/mixed ownership posting references, foreign warehouse, lot and serial reference rejection with no side effects.
- Actual-quantity posting, duplicate request protection, same request ID/different payload rejection, retry after corrected precondition.
- Transaction rollback for conflicting paired entries and audit-write failure.
- Opposite-direction transfer deadlock avoidance; competing issue/reservation, issue-vs-reservation and serial transfer concurrency.
- Serial receipt/issue/return atomicity, multiple serials with sequential ledger snapshots, simultaneous transfer serial operations.
- Location mass/capacity validation including missing item weight, unit conversion, exact-capacity acceptance and concurrent receipt capacity protection.
- Tenant-scoped reporting read behavior.

**Inventory reservation lifecycle finding confirmed by source:**
- `WmsInventoryReservationService` has public application methods `reserve` and `consume`; the inspected source has no release/reversal operation.
- `reserve` validates active tenant/membership permission, active warehouse/location/item, tracking/lot and serial identities, frozen-count scope, then locks and increments `reserved_qty` only if `available_qty` is sufficient.
- `consume` locks the same stock references/balance, checks reserved quantity, and decrements `reserved_qty`; the actual picked-stock movement is handled separately by the inventory posting boundary in the picking transaction.
- `WmsOutboundShipmentService.release` means changing a fully allocated DRAFT shipment to RELEASED; it does **not** release reservations. This naming must not be interpreted as reservation compensation.
- Shipment allocation reserves quantities in the same transaction as allocation rows/serial evidence. Transaction rollback protects partial writes for exceptions, but the application has no inspected explicit reservation release path for abandoned allocations or draft shipment cancellation.
- This is a lifecycle gap requiring a safe cancellation/reallocation design. A future change must reconcile shipment and allocation states, reservation buckets, serial allocation rows, picked quantities, tenant locks, idempotency, audit atomicity, and state transition constraints. Do not implement a naked reserved-quantity decrement.

**Query/API evidence:**
- Inventory balance queries support tenant scope and optional item, warehouse, location and stock-status filters, bounded pagination (size 1–200).
- Ledger queries support tenant scope and optional item, warehouse, location and movement-type filters, bounded pagination. Ledger response includes movement group/request IDs, entry number, movement, stock status, quantity delta, before/after balance, actor membership, occurred-at and notes.
- The query service validates permitted filter values; source review alone does not certify every HTTP response/security mapping.

**Remaining CAP-004 verification gaps (not proven missing features):**
1. Full schema constraints/indexes and consistency reconciliation between on-hand, reserved and available projections vs immutable ledger.
2. Complete serial status transition matrix, cross-workflow serial allocation/consumption and lost/damaged/returned edge cases.
3. Reservation lifecycle race and rollback evidence across allocation transaction, pick consumption, shipment dispatch, allocation rework and frozen stock-count interactions.
4. Every movement type's direction, reference requirements, permitted stock-status transition, paired-entry rules and idempotency contract.
5. Authenticated HTTP-level coverage for inventory query/post/reservation routes and DTO/error/pagination behavior.

CAP-004 remains **IN PROGRESS**: the reviewed MySQL suite is notably strong for concurrency, atomic rollback and tenant-reference rejection, but lifecycle and schema/ledger reconciliation are not yet fully verified.


### 5.9 CAP-005 / CAP-006 focused receiving and fulfillment review (2026-12-01)

**Evidence reviewed:** `WmsInboundReceivingService`, `WmsOutboundShipmentService`, `WmsInventoryReservationService`, `WmsPickingManagementService`, `WmsShippingManagementService`, and the MySQL integration-test method inventory in inbound receiving and outbound/picking/packing/shipping suites.

**Inbound receiving — source-confirmed behavior:**
- Receipt creation is tenant-scoped and requires an active warehouse, active supplier with SUPPLIER role, and active receivable receiving location.
- Receipt lines are mutable only while the receipt is DRAFT; each line is tied to an active purchasable stock item and its base UOM.
- Posting accepts the complete set of stored receipt lines exactly once in one command. Each line must satisfy received = accepted + rejected; rejected quantity requires a reason; accepted quantity is the only quantity posted into AVAILABLE stock.
- Expected quantity is currently an upper bound when it is positive. Over-receipt is rejected. Under-receipt is accepted, but the whole receipt is then posted/terminal; no remaining-open quantity or subsequent receipt command was found in this service.
- LOT quantities must exactly reconcile to accepted quantity. SERIAL / LOT_AND_SERIAL accepted quantity must be a whole number equal to the number of unique serial inputs; lot assignment is enforced for LOT_AND_SERIAL.
- Posting facts, lot links, inventory posting, serial links, receipt terminal state and audit are in one transaction; posting/audit failures should roll back the receipt transaction.
- Posting is explicitly maker/checker at service level: the posting membership cannot be the receipt creator.
- No receipt edit-after-post, cancellation, correction, or reversal command was found in the inspected service. This is not proof that no compensating inventory adjustment can be made; it is a missing receipt-document lifecycle path in the reviewed application surface.

**Inbound MySQL evidence found:**
- Accepted plus rejected quantity does not inflate stock with rejected units.
- Rejected-only receipt completes without inventory/ledger entries.
- Received-quantity mismatch rolls back receipt facts, stock and posting audit.
- Serial receipt registers and links serial identities transactionally; duplicate serial input is rejected without stock/receipt side effects.
- Foreign-tenant line references are rejected with rollback; tenant-isolated receipt/reference behavior is covered.
- Not yet established by the inspected test-method inventory: over-receipt boundary, under-receipt business acceptance policy, partial receipt continuation, lot-and-serial mixed cases, posting rollback after each later-stage traceability write, and HTTP-level route contract.

**Outbound allocation and picking — source-confirmed behavior:**
- Shipment allocation is allowed only while shipment is DRAFT, and cumulative allocation is capped at requested line quantity.
- Each allocation calls the reservation boundary before writing allocation/serial evidence; all operations share the surrounding transaction. Reservation locks the stock bucket and checks available quantity, frozen stock-count scope, item/lot/serial identity and existing serial allocation.
- Shipment release is allowed only when every line is fully allocated. It changes DRAFT to RELEASED; it does not consume or release reservation.
- Picking task creation is only for RELEASED shipments and copies allocation buckets/serial identities into task lines. Picking confirmation is allowed only for the assigned member on an IN_PROGRESS task, caps cumulative picked quantity at planned allocation, validates staging location, consumes the reservation, and posts a source-to-staging TRANSFER in the same transaction.
- Partial picking quantities are representable at line level as PARTIALLY_PICKED. However, the reviewed route/service inventory did not establish a short-pick resolution, allocation reduction/replacement, or cancellation path for remaining unpicked demand.
- Picking completion updates shipment to PICKED only when every task line is fully picked. This is distinct from shipment SHIPPED, which is reached through the shipping service's final issue workflow.
- No outbound shipment cancellation or allocation release/reallocation command was found in the inspected application surface. The schema's CANCELLED states and test names must not be treated as proof of a callable compensation path.

**Outbound MySQL evidence found:**
- Partial allocation reserves stock and prevents release until full allocation.
- Over-allocation rolls back reservation and allocation rows.
- Serial allocation must match quantity and cannot allocate the same serial twice.
- Picking consumes reservation and transfers stock to staging atomically.
- Tests cover packing quantity/seal prerequisites, serial traceability, tenant isolation, foreign/mixed-tenant references, duplicate picking/packing request IDs, shipping audit failure rollback, and concurrent shipment release.
- A test named `rejectedPartialReleasePreservesShipmentStateAndReservation` confirms failed release preserves the state/reservation; it is not reservation cancellation.
- Not yet established by the inspected test-method inventory: short-pick closeout/reallocation, allocation release, shipment cancellation before/after picking, pick reversal from staging, partial shipment dispatch, and route-level authenticated behavior.

**CAP-005 / CAP-006 status:** IN PROGRESS. The baseline supports one-shot receipt posting with accepted/rejected reconciliation, and an allocation → picking → staging chain with transactional reservation consumption. Material product-policy questions remain before adding lifecycle commands:
1. Should under-receipt close the receipt permanently, or permit multiple receipt sessions against one expected document?
2. Should over-receipt be prohibited universally, or permitted only with explicit tolerance/approval?
3. How should short picks be resolved: reduce allocation and release unpicked reservation, substitute/reallocate, or keep shipment blocked?
4. Which shipment states are cancellable, and what is the disposition of already-picked stock in staging?
5. Is a separate return/receiving workflow required for shipped goods, or is return handling explicitly out of scope for the first WMS release?

Do not implement reservation release, shipment cancellation, short-pick compensation or receipt reversal until these state/quantity rules are decided and a serial-aware, ledger-safe compensation design is reviewed. No runtime code or schema was changed in this audit.


**Shipping handoff — additional source review:**
- The shipping command is accepted only for a PACKED shipment and only from a membership other than the shipment creator. It validates a completed packing session, sealed packages, exact package-line versus picked-line quantity reconciliation, and requires each shipment line to have picked quantity equal to allocated quantity with no prior shipment quantity and allocated + cancelled = requested.
- Final ISSUE legs are reconstructed from the recorded picking confirmation ledger movements for ordinary/lot stock, or from the exact packed serial identities currently located in active STAGING locations. Missing or mismatched staging ledger evidence blocks shipping.
- The final ISSUE posting, line/allocation shipped quantities, serial SHIPPED state, shipment SHIPPED transition and audit event share one transaction. The existing MySQL test inventory includes `shippingAuditFailureRollsBackFinalIssueAndShipmentTransition`.
- The shipping list exposes only PACKED and SHIPPED shipments. No partial dispatch command or post-shipment return/correction workflow was found in the inspected service. Although schema/status fields include partial-shipment concepts, the current ship command enforces full picked-versus-allocated reconciliation for every line; a partial shipment workflow must not be assumed from status names alone.


### 5.10 CAP-005 focused putaway source review (2026-12-01)

**Evidence reviewed:** `WmsPutawayManagementService` source and `WmsPutawayManagementMySqlIntegrationTest` source. This section is source evidence, not a claim that every HTTP path or edge case is certified.

**Source-confirmed workflow and invariants:**
- Tasks can be created only from POSTED inbound receipts. Task lines reference receipt lines and accepted quantities; aggregate planned putaway quantities are capped at unallocated accepted quantities per receipt line/lot, excluding cancelled tasks.
- Destination must be active, belong to the task warehouse, be a storage-capable location (STORAGE/RACK/SHELF/BIN), and differ from the receiving source. Location mixing rules for SKU/lot are validated when creating the task and again at confirmation.
- Serial-tracked lines require planned quantity to be whole and equal the assigned serial count; serials must belong to the posted receipt line and remain AVAILABLE at the receiving location/warehouse. Duplicate serial assignment within a task request is rejected.
- Task state progression is DRAFT → READY → ASSIGNED → IN_PROGRESS → COMPLETED. READY requires at least one line. Assignment accepts READY or ASSIGNED and requires an active tenant membership. Start requires ASSIGNED and the assigned membership. Confirmation requires the assigned membership and an IN_PROGRESS task.
- Confirmation quantity is bounded by remaining planned quantity. Confirmation is request-ID idempotent and rejects replay with a changed payload. Serial-tracked confirmation moves exactly one selected serial per confirmation; non-serial confirmation rejects serial IDs.
- Confirmation posts paired source/destination TRANSFER legs through inventory posting, inserts confirmation evidence, updates cumulative confirmed quantity and line status, and completes the task only when all lines are COMPLETED. Confirmation, posting, line/task state and audit use the transactional service boundary.
- No cancellation or rework/compensation command was identified in the reviewed putaway service. Do not infer reversibility from the presence of CANCELLED line/task states alone.

**Verification boundary:** MySQL integration source includes positive movement and serial-specific putaway behavior, partial confirmation leaving the task IN_PROGRESS, and foreign-tenant task/line and serial reference rejection with side-effect assertions. This focused review did not certify HTTP permission/serialization, all rollback points, destination capacity policy, concurrency of competing confirmations, cancellation/reversal, or full reconciliation across receipt/putaway/inventory projections.

**CAP-005 remains IN PROGRESS.** Receiving and putaway source behavior is now documented. Remaining verification and product decisions include partial receipt continuation, receipt correction/reversal, putaway cancellation/rework, and explicit route-level coverage. No runtime/schema change was made.


### 5.11 CAP-007 focused inter-warehouse transfer source and MySQL test review (2026-12-01)

**Evidence reviewed:** `WmsInterWarehouseTransferService`, `WmsInterWarehouseTransferServiceTest`, and transfer-focused test cases embedded in `WmsOutboundShipmentMySqlIntegrationTest`. Findings below distinguish service invariants from explicitly identified MySQL test evidence.

**Source-confirmed workflow and invariants:**
- Transfer creation requires 1–200 lines, active distinct source and destination warehouses within the same tenant, active stock items, and one or more allocations per line. Allocation totals must exactly equal requested line quantity. Source and destination locations must be active and belong to their respective warehouses. Lot tracking must match item tracking configuration; serial allocation quantities must equal unique serial identity counts, and serials must currently be AVAILABLE at the selected source bucket.
- Release is permitted only from DRAFT, requires at least one line, requires every line to be fully allocated, validates serial allocation counts, and checks aggregate AVAILABLE inventory by source location/item/lot before transition to RELEASED.
- Dispatch supports RELEASED, IN_TRANSIT and PARTIALLY_RECEIVED transfers. It accepts selected allocation quantities up to each allocation's undispatched remainder. Serial dispatch requires exact unique serial identities. Inventory dispatch posting and transfer/line/allocation counters, serial transit state, status and audit updates share the transactional command boundary.
- Receiving is permitted only from IN_TRANSIT or PARTIALLY_RECEIVED. The receiver must be independent of the recorded dispatcher. Each allocation reconciles positive quantities across GOOD, DAMAGED and SHORT, bounded by outstanding dispatched quantity. Serial quantities must match exact unique serial identity lists; good and damaged serials post to destination AVAILABLE/DAMAGED, while short serials are marked LOST. Aggregate undispatched/outstanding/reconciled quantities determine IN_TRANSIT, PARTIALLY_RECEIVED or RECEIVED.
- Commands record request IDs by transfer and command type. Duplicate command request IDs are rejected. Tenant-scoped header/allocation/serial lookups and membership permission resolution are enforced in the service.
- No transfer cancellation, post-dispatch reversal, or discrepancy correction/reopen command was identified in the reviewed service. Do not infer these capabilities from status or schema labels.

**MySQL test evidence identified:**
- `interWarehouseTransferDispatchesAndReceivesPartialGoodDamagedAndShortQuantities` exercises a 5-unit allocation, partial dispatch of 4, receipt of 2 GOOD + 1 DAMAGED + 1 SHORT, then dispatch and receipt of the remaining unit; it asserts source/destination balances, statuses and dispatch/receipt ledger movement counts.
- `duplicateDispatchAndReceiptRequestIdsCannotMoveTransferStockTwice` verifies duplicate dispatch and receive request IDs do not repeat ledger effects and verifies audit operations.
- `serialTransferPreservesIdentityAcrossTransitAndReconcilesDamagedAndLostSerials` verifies serials enter IN_TRANSIT with no current warehouse/location, then become AVAILABLE, DAMAGED and LOST after receiving reconciliation.
- Unit tests cover deterministic pagination limits, negative/oversized page rejection, invalid resolved tenant/membership identity, and missing read permission.

**Verification boundary / remaining audit:** The focused evidence above does not yet establish complete HTTP authorization/route coverage for every command, audit-failure rollback for each dispatch/receive branch, concurrent dispatch-versus-receive race behavior, tenant isolation for every nested transfer resource, ledger reconciliation under all partial/multi-allocation combinations, or safe correction/reversal policy for LOST/DAMAGED stock. Inspect the transfer controller HTTP tests and remaining integration tests before marking CAP-007 complete.

**CAP-007 transfer remains IN PROGRESS.** No runtime or schema change was made.


**Additional HTTP boundary review:** `WmsInterWarehouseTransferController`, `WmsInterWarehouseTransferControllerHttpTest`, and `WmsInterWarehouseTransferHttpAuthBoundaryTest` were inspected after the initial service review. The controller exposes six mappings: list, detail, create, release, dispatch and receive. The auth-boundary test exercises unauthenticated rejection for all six routes and verifies the service is not called. The controller HTTP test additionally covers bounded pagination forwarding, stable bad-request mapping for oversized page size, empty-line rejection and zero planned allocation quantity rejection before service invocation. It does not yet prove authenticated request-to-service forwarding and validation/error contracts for release, dispatch and receive individually, nor full authorization/tenant isolation (those remain service-level responsibilities and require separate evidence).


### 5.12 CAP-007 stock count and inventory adjustment source/MySQL test review (2026-12-01)

**Evidence reviewed:** `WmsStockCountManagementService`, `WmsInventoryAdjustmentService`, and `WmsStockCountMySqlIntegrationTest`. The integration test class contains both stock-count and adjustment lifecycle regression cases.

**Stock count source-confirmed behavior:**
- Supports FULL_COUNT, CYCLE_COUNT and SPOT_COUNT; BLIND and OPEN modes; scopes are bounded to 1–100 unique active locations in one active warehouse.
- Planning transitions DRAFT → PLANNED. Start locks tenant/warehouse/scoped locations, checks overlapping active freezes, rejects outstanding reservations, captures a bucket-level on-hand snapshot, and freezes stock in the same transaction. Posting paths use matching scope locks/freeze checks.
- Count results support rounds and serial observations. BLIND mode omits expected quantity from the counter view. Discrepancy requires an independent stable recount; same counter cannot recount their own discrepancy.
- Submission requires every line to have a stable final result. Each line must be independently reviewed; creator, final reviewer and approver are separated by four-eyes checks. Variance approval retains the freeze pending adjustment; no-variance approval completes the count and releases the freeze.
- Cancellation is limited to DRAFT, PLANNED and IN_PROGRESS; submitted/reviewed counts cannot be cancelled. Cancellation marks lines/scopes and releases freeze; source has a fallback to release freeze even if a scoped location becomes inactive.
- Unexpected items can be added as zero-expected lines. Serialized variance compares exact serial identity sets, not just quantity.

**Adjustment source-confirmed behavior:**
- Count-linked adjustment creation requires an APPROVED count that remains frozen, prevents another active adjustment link, uses the latest submitted count result, and records allocation deltas against snapshot quantities. Serialized count adjustment compares exact expected/observed serial sets and refuses unsupported non-AVAILABLE serialized stock-status mapping.
- Manual adjustment supports CORRECTION, OTHER, LOSS and FOUND with required reason code/description and 1–200 allocations. Manual serial-tracked adjustments are explicitly rejected; serialized correction must use the count-linked serial-evidence workflow.
- Manual adjustment approval/posting revalidates current bucket baseline, available quantity for negative changes, active count freeze, and creator/checker separation. Stock mutations delegate to `WmsInventoryPostingService`; this service does not directly mutate balances/ledger.
- Posting is transactional across allocation batches and audit/state transition. A later stale allocation must roll back earlier postings.

**MySQL integration test evidence identified:**
- Freeze/snapshot and cancellation release; outstanding reservation blocks count start; reservation/receipt/transfer/adjustment posting is blocked by active frozen scopes.
- Snapshot/start racing with receipt produces one consistent boundary; overlapping active counts cannot freeze the same location twice.
- BLIND mode does not expose expected quantity; OPEN mode is permission-gated. Discrepancy requires independent recount. Serial result persists only distinct identities matching counted quantity; foreign-tenant serial is rejected.
- Variance requires independent review and four-eyes approval, remains frozen, then posts only through its linked adjustment and releases freeze atomically. No-variance count completes and releases freeze.
- Serialized variance can restore a previously LOST serial as found and mark missing serials LOST. Tenant list/detail/workflow and foreign warehouse/location/serial references have regression tests.
- Manual adjustment tests cover supported types/directions, independent approval, stale baseline at approval and posting, reserved-stock protection, active freeze blocking, mixed-tenant bulk references with no partial writes, dedicated permission, cross-tenant public ID rejection, multi-allocation rollback, and receipt race baseline rejection.

**Verification boundary / remaining audit:** This focused review does not certify every controller/HTTP route and permission combination, every adjustment audit-failure rollback point, all status-transition concurrency combinations, correction of an already POSTED adjustment, recount-round upper bounds/operational UX, or all serial stock statuses beyond the explicitly supported AVAILABLE mapping. The service surfaces reviewed do not establish post-posting adjustment reversal or reopening submitted/reviewed counts. These should not be inferred from schema status labels.

**CAP-007 stock count and adjustment remain IN PROGRESS.** No runtime or schema change was made.

### 5.13 CAP-007 replenishment planning and execution source/MySQL test review (2026-12-01)

**Evidence reviewed:** `WmsReplenishmentPlanningService`, `WmsReplenishmentTaskService`, `WmsReplenishmentPlanningMySqlIntegrationTest`, `WmsReplenishmentConcurrencyMySqlIntegrationTest`, and `WmsReplenishmentTaskController`.

**Planning/rule source-confirmed behavior:**
- Rule types are MIN_MAX and MANUAL. Rule scope is a same-tenant active warehouse, active stock item, and two distinct active locations in that warehouse. Rule create/update/deactivate are tenant-scoped; update/deactivate use optimistic version checks.
- Planning requires both rule-manage and task-create permission. Only one open task per rule is allowed. MIN_MAX calculates target minus destination on-hand, triggers only when destination on-hand is at/below minimum, and caps quantity by optional maximum. MANUAL requires explicit requested quantity.
- Planned quantity is capped by available source stock. Source allocation is bucketed by active lot for lot-tracked items and by un-lotted stock for non-lot-tracked items. Serial-tracked planned quantities must be whole units. Planning creates READY task documents/lines only; it does not reserve stock or post inventory.
- The current MIN_MAX destination calculation sums `on_hand_qty` across all stock-status buckets at the destination (without a stock-status predicate), while source supply is restricted to AVAILABLE. This behavior is source-confirmed but its business correctness is **UNVERIFIED**: the product rule must decide whether minimum stock uses physical on-hand, AVAILABLE, or available-after-reservations, and how quarantined/damaged/expired/blocked stock affects the threshold. Do not change the calculation until that rule is explicit and covered by targeted tests.
- Planning uses the tenant-local business date helper for task numbering, rather than JVM default date.

**Task execution source-confirmed behavior:**
- Task lifecycle: READY → released READY → ASSIGNED → IN_PROGRESS → COMPLETED. Task operations use tenant-scoped access, permission checks and optimistic versions where state transition commands require them.
- Manual task creation validates warehouse/item/source/destination/lot scope and source availability; it creates work documents without changing inventory. Replenishment is same-warehouse only.
- Confirmation is partial-capable, bounded by remaining planned quantity, and posts a paired source-to-destination TRANSFER through `WmsInventoryPostingService`. Serial confirmation validates unique exact serial identities and posts per-serial movement inside the enclosing transaction. Confirmation records actor/request evidence and refreshes task status.
- Confirmation request IDs prevent duplicate stock movement. Reversal is a separate permissioned command, requires an independent actor from the original confirmation, rejects already-reversed confirmations, and posts the inverse movement while restoring task-line confirmed quantity. Serial reversal uses original confirmation serial evidence.
- Cancellation requires a reason and cancels pending/in-progress/partially-completed task lines and allocated serial task evidence. It does not itself reverse already-posted MOVE confirmations; those require the separate reversal command. This distinction is source-confirmed and needs explicit user/operator workflow documentation.

**MySQL integration and concurrency test evidence identified:**
- MIN_MAX target calculation, maximum cap, source availability cap, and no reservation side effect.
- Insufficient source quantity creates only the safely available planned amount; one open task per rule is enforced under rule lock.
- Lot-tracked planning creates one line per active available lot; serial confirmation/reversal preserves exact identity.
- Partial confirmation, one-time reversal, count-freeze blocking, over-plan confirmation rejection, same-warehouse restriction, manual task creation without stock mutation, tenant/foreign resource rejection and persisted permission denial.
- Concurrency tests cover simultaneous confirmations from different tasks against a shared source bucket, same-line planned-quantity cap, simultaneous reversal requests (one winner), and duplicate confirmation request IDs with unchanged ledger/balances.

**HTTP verification boundary:** The task controller exposes list/detail/create/release/assign/start/confirm/cancel/reverse. The current `WmsReplenishmentHttpBoundaryTest` only asserts unauthenticated rejection for rule list/detail and task list/detail. Authenticated forwarding, DTO validation, and route-level authorization/error behavior for task mutations and reversal are not established by that test class. Planning controller route coverage must be separately traced before CAP-007 is complete.

**Remaining verification/product gaps:** Define MIN_MAX stock basis (all physical on-hand vs AVAILABLE vs available quantity after reservations); test destination stock-status and reservation combinations; verify cancellation after partial completion leaves posted movements intentionally visible and operator guidance explains separate reversal; add route-level authenticated/negative permission coverage for mutation endpoints; verify all rollback/audit-failure and nested tenant-reference boundaries. No runtime/schema change was made.

**CAP-007 replenishment remains IN PROGRESS.**


### 5.14 CAP-008 operational reporting source, permission and query-scope audit (2026-12-01)

**Evidence reviewed:** `WmsOperationalReportingService`, `WmsOperationalReportingController`, `WmsOperationalReportingTenantQueryScopeTest`, `WmsOperationalReportingHttpBoundaryTest`, and the MySQL cases `operationalSummarySeparatesAllSevenWorkflowAggregatesAcrossTenants` / `operationalSummaryIsReadOnlyAndStrictlyScopedToAuthenticatedTenant` in `WmsInventoryPostingMySqlIntegrationTest`. Cross-checked the current API reference, route-boundary review, and historical Stage 12 reporting acceptance contract.

**Implemented reporting surface (source-confirmed):**
- One tenant endpoint: `GET /api/wms/v1/tenants/current/reports/operational-summary`. Controller requires an authenticated `WmsAuthenticatedPrincipal` and passes it to the application service.
- Service resolves persisted user + membership access, compares user/tenant/membership identifiers against the principal, and requires `WMS_OPERATIONAL_REPORT_READ` before querying.
- Read-only transaction. Output includes a UTC generation timestamp, explicit `ALL_TENANT_DOCUMENTS_CURRENT_STATUS` scope, inventory position (on-hand, reserved, AVAILABLE quantity, distinct item count, warehouses with inventory), and status-count aggregates for inbound receipts, putaway tasks, outbound shipments, inter-warehouse transfers, replenishment tasks, stock counts, and inventory adjustments.
- Each of the seven workflow table names comes from a fixed internal allowlist; each aggregation uses a tenant predicate and groups by current status. No client-supplied table/filter/order SQL is accepted.
- Inventory aggregate is tenant-filtered. `onHandQty` sums all stock-status buckets; `reservedQty` is separate; `availableQty` sums only AVAILABLE bucket available quantity. The report is a current-position/status summary, not a historical date-window report.

**Verification evidence:**
- Unit query-scope test verifies the inventory aggregate and all seven workflow queries receive the resolved tenant ID.
- MySQL tenant A/B test seeds different statuses across all seven workflow domains and verifies each tenant sees only its own one-document aggregate and expected status.
- MySQL read-only test checks tenant-specific inventory values, confirms ledger row count does not change, checks timestamp/status-scope and seven response keys, and verifies missing `WMS_OPERATIONAL_REPORT_READ` is denied at service boundary.
- HTTP boundary test verifies anonymous request returns 401 and reporting service is never invoked.
- The current authenticated DAST workflow has run at PR-level, but its general API scan result is not equivalent to report-specific positive/negative permission and tenant-substitution coverage.

**Confirmed feature-scope gaps / not implemented in the inspected reporting package:**
- No dedicated report endpoints or report-specific query services were found beyond operational summary.
- No inventory ledger/movement report, inventory aging/expiry report, receiving/putaway detail report, picking/packing/shipping throughput report, transfer discrepancy report, replenishment effectiveness report, stock-count variance report, adjustment history report, or productivity report endpoint was identified.
- No report date range, warehouse/location/item/status filter contract, pagination, CSV/XLSX export, scheduled report delivery, saved report definition, or asynchronous report job was found in this package.
- Do not treat the legacy dashboard endpoint as a WMS reporting substitute. Historical Stage 12 contract explicitly isolates legacy dashboard behavior and scopes the WMS operational summary to authoritative tenant WMS sources.

**Verification / performance gaps:**
- HTTP test covers unauthenticated denial only. No reporting-specific authenticated HTTP success, authenticated missing-permission HTTP denial, principal mismatch, or foreign-tenant filter substitution test was found. Service-level missing-permission and MySQL tenant A/B tests exist, so this is an HTTP-boundary verification gap, not evidence of a known authorization bypass.
- Query-scope tests establish tenant predicates, but no representative EXPLAIN/query-plan, high-cardinality load, latency, or large-tenant aggregation benchmark was identified. Index suitability for `(tenant_id, status)` on every source and the `inventory_balances` aggregate remains to be measured rather than assumed.
- Current summary has no time-window filters and reports all current tenant documents; this is explicit behavior, not a date-filter defect.

**Scope decision boundary:** The Stage 12 architecture explicitly delivered this read-only operational summary and warned against unrestricted analytics expansion. Additional report catalogue, date semantics, filters, pagination, export, scheduling, retention, and performance targets require product prioritization and bounded design. This audit records likely feature gaps; it does not authorize building all reports or introducing a reporting warehouse/event platform.

**CAP-008 remains IN PROGRESS.** No runtime or schema change was made.


### 5.15 CAP-009 Platform Administration source and verification audit (2026-12-01)

**Evidence reviewed:** `PlatformControlPlaneController`, `PlatformControlPlaneReadService`, `PlatformSecurityConfiguration`, `PlatformPermissionEvaluator`, `PlatformCredentialAuthenticationService`, `PlatformLoginThrottlePort`, `PlatformOperatorRoleAdministrationService`, `PlatformTenantLifecycleApplicationService`, `PlatformSupportGrantAccessEvaluator`, `WmsPlatformBootstrapService`, platform controller/HTTP/JWT/permission/MySQL tests and the current platform HTTP/authentication contracts.

**Source-confirmed surface at 2026-12-05:** 12 route methods cover operator and tenant inventory reads, operator role assignment/revocation, tenant lifecycle transitions, support-grant request/approve/reject/revoke and one scoped tenant-metadata read. Application services derive actors from the platform principal and check current persisted permissions. Read APIs are bounded and mask operator email. Platform JWT chain is separate, stateless, bearer-only and disabled by default.

**Implemented security foundations:** persisted fail-closed permission evaluation; five-minute MFA freshness for HIGH/CRITICAL permissions; no self role assignment/revocation; no routine PLATFORM_OWNER assignment/revocation; delegation ceiling; time-limited four-hour support grants; exact tenant/scope/permission/MFA revalidation and transactional access audit. Only TENANT_METADATA_READ has a verified support consumer.

**Confirmed gaps:** platform login HTTP and end-to-end MFA/recovery/step-up are absent; V37 has an opt-in MySQL login-throttle persistence adapter/configuration, but no production credential → MFA → JWT HTTP composition; only V33's reserved PLATFORM_OWNER mapping is established, not a complete six-role matrix; V34 bootstrap-state schema and bootstrap-token cryptography exist but are not connected to a production state consumer, secure delivery or owner-enrollment route; no first-owner provisioning path was verified; no platform tenant-create or operator create/invite route exists; central identity/console/product adapter remain future work.

**Verification gaps:** existing HTTP tests cover anonymous rejection, tenant-principal rejection and platform-principal reachability, but do not constitute a complete persisted-permission/MFA denial matrix across route families. Controller tests mock service boundaries. Tenant lifecycle operation-reference idempotency/concurrency and audit cardinality need exact MySQL evidence. Deployment key separation cannot be proven from repository source.

**Safety boundary:** no first operator, role grant, credential, platform JWT enablement, support-scope expansion or production secret change was performed. See [CAP-009 detailed audit](wms-platform-administration-cap009-audit-2026-12-01.md). CAP-009 remains IN PROGRESS.


## 6. CAP remediation program — parallel execution register

**Program decision:** CAP-009 and subsequent capability audits continue in parallel with remediation of evidence-backed gaps from CAP-001 through CAP-008. Completion of a later CAP is not a prerequisite for fixing an earlier CAP gap.

### 6.1 Remediation rules

Every remediation item must pass the following sequence:

1. Revalidate the finding against the current `main` source, migrations, tests and current product contracts. Historical audit findings are leads, not proof that a gap still exists.
2. Identify the root cause and affected domain boundaries, including tenant scope, authorization, transaction behavior, concurrency, audit and operational impact.
3. Classify the work as a confirmed defect, missing capability, verification gap, documentation drift, or product decision required.
4. Implement only when expected behavior is supported by an approved contract. Do not invent business semantics for cancellation, reversal, stock availability, reporting, or role grants.
5. Add focused regression evidence at the correct layer. Prefer MySQL/Testcontainers for persistence, transaction and concurrency claims; HTTP tests must prove route-to-service behavior rather than merely mocked reachability.
6. Update the relevant domain audit and this register in the same PR as source changes.
7. Run required Backend CI, CodeQL, OSV and authenticated DAST checks. Investigate failures to root cause; do not treat blind reruns as remediation.
8. Merge only after required checks pass and the PR head is verified unchanged.
9. When another remediation or audit PR merges first, refresh the base, resolve documentation/source overlap deliberately, and rerun the required checks against the updated merge result.

### 6.2 Parallel work lanes

| Lane | Scope | Execution policy |
|---|---|---|
| A — Active capability audit | CAP-009, then CAP-010 onward | Continue source/test/contract audit and publish evidence-backed findings |
| B — Earlier CAP remediation | CAP-001–008 | Revalidate and fix confirmed gaps in bounded, independently reviewable PRs |
| C — Cross-cutting verification | Tenant isolation, authorization, temporal behavior, migrations, workers, observability | Reuse shared test infrastructure; avoid conflicting edits and duplicate coverage |

### 6.3 CAP-001–008 remediation backlog

The following are the current candidate workstreams. Their historical findings must be revalidated before implementation. A candidate is not considered committed scope until its acceptance contract is clear.

| CAP | Candidate remediation | Initial priority | Current classification / guardrail |
|---|---|---:|---|
| CAP-001 | Keep the capability register, evidence links, status vocabulary and remediation traceability current | P0 | Governance work; never infer completion from file counts or merged audit-only PRs |
| CAP-002 | Complete permission-risk-to-command traceability, tenant isolation and identity/membership lifecycle verification; resolve single-operator UMKM operating-profile gap | P0 | Mixed confirmed verification gaps and product/security decisions; do not weaken Owner or SoD restrictions without approval |
| CAP-003 | Tenant-scoped supplier/customer/carrier management and master-data lifecycle | P1 | Candidate missing capability; first decide ownership contract and revalidate absence of application/API surfaces |
| CAP-004 | Reservation release/reversal lifecycle, cancellation compensation, valuation/costing and negative-stock policy | P0 | High-integrity domain; business semantics and ledger invariants must be approved before implementation |
| CAP-005 | Receiving edit/cancel/reversal, discrepancy, partial/over-receipt and lot/serial lifecycle | P0 | Distinguish missing commands from intentional immutable posted receipts; define compensation rules first |
| CAP-006 | Putaway cancel/reopen/reversal, partial execution and movement invariants | P0 | Define safe state transitions and stock movement compensation before adding commands |
| CAP-007 | Outbound/picking/packing/shipping cancellation and partial dispatch; transfer, count, adjustment and replenishment edge cases and HTTP authorization evidence | P0 | Multiple bounded workstreams; preserve four-eyes controls, tenant scope and posting invariants |
| CAP-008 | Reporting catalogue, filters/date semantics, pagination/export and query performance | P1 | Product scope decision required; current operational summary is not evidence that every report is required |

### 6.4 CAP-009 and later audit continuity

CAP-009 remains IN PROGRESS. Its current detailed findings and safety boundaries remain in `wms-platform-administration-cap009-audit-2026-12-01.md`. Do not create the first Platform Owner, grant platform roles, enable platform JWT, expand support scopes, or change production credentials as part of routine remediation.

CAP-010 onward remain audit candidates, not completed capabilities. New CAP findings must be added to the relevant audit section and linked to concrete source/test evidence.

### 6.5 Remediation status ledger

Use the following status vocabulary for each actionable finding:

- `NEEDS_REVALIDATION` — historical finding not yet checked against current main.
- `CONFIRMED` — current source/test evidence confirms the gap.
- `DESIGN_REQUIRED` — expected behavior needs product/security decision.
- `READY` — acceptance contract and implementation boundary are clear.
- `IN_PROGRESS` — implementation or verification PR is open.
- `BLOCKED` — dependency or explicit decision prevents safe implementation.
- `VERIFIED` — implementation and required regression evidence are merged and rechecked on main.
- `ACCEPTED_GAP` — explicitly deferred with documented rationale and owner.

No CAP or finding may be marked COMPLETE solely because its audit document or a test-only PR was merged.


### 5.16 CAP-007 stock-count lifecycle closure revalidation (2026-12-04)

A focused re-read of the current `WmsStockCountManagementService` and the complete `WmsStockCountMySqlIntegrationTest` confirms that the lifecycle evidence previously described as incomplete is now present in the MySQL-backed suite. This follow-up narrows the remaining CAP-007 work rather than treating all stock-count and adjustment concerns as one unresolved item.

**Lifecycle and invariant coverage verified in the current test source:**
- Snapshot/freeze/cancel: `startCapturesOnHandSnapshotFreezesLocationAndCancellationUnfreezesIt`; inactive scoped location fallback: `cancellationStillReleasesFreezeWhenScopedLocationBecomesInactive`.
- Reservation and posting interactions: `stockCountCannotStartWhileScopedInventoryHasOutstandingReservations`, `reservationCannotChangeAvailabilityInsideAFrozenCountLocation`, and `transferIsBlockedWhenEitherSourceOrDestinationLocationIsFrozen`.
- Snapshot boundary and overlap concurrency: `stockCountStartRacingWithReceiptKeepsSnapshotAndFreezeAtOneConsistentBoundary`, `overlappingActiveCountCannotFreezeTheSameLocationTwice`, and `receiptTransferAndStockCountSnapshotReconcileAcrossBothLocations`.
- Blind/open read behavior, discrepancy and recount: `blindCountReadDoesNotExposeExpectedQuantityToCounter`, `openCountExposesExpectedQuantityOnlyToAnAuthorizedCounter`, and `discrepancyRequiresIndependentStableRecount`.
- Serial identity: `serialResultPersistsOnlyDistinctSerialsMatchingTheCountedQuantity`, `stockCountResultRejectsForeignTenantSerialWithoutPersistingObservation`, and serialized variance tests verify found/lost serial outcomes.
- Review/approval and variance posting: `varianceRequiresIndependentReviewAndFourEyesApprovalAndRemainsFrozen`, `approvedVariancePostsOnlyThroughItsLinkedAdjustmentAndReleasesFreezeAtomically`, and `approvedCountWithoutVarianceCompletesAndReleasesLocationFreeze`.
- Tenant and parent-child boundaries: `stockCountListDetailAndWorkflowCommandsAreIsolatedAcrossTenants`, `stockCountRejectsBulkLocationSetContainingForeignTenantLocationAtomically`, `stockCountCannotRecordAnotherOwnedCountsLineAgainstTheWrongParent`, and `tenantCannotRecordAResultAgainstAnotherTenantsCountLine`.

The tests execute the real service and MySQL 8.4 Testcontainers persistence path, not mocked repositories. Together they cover the specific freeze/snapshot, recount, variance approval/posting, cancellation and concurrent observation dimensions named in CAP007-F02.

**Closure boundary:** CAP007-F02 is closed for the current stock-count lifecycle and persistence invariants. This does not close CAP007-F03 inventory-adjustment SoD/correction/reversal policy, post-posting adjustment reversal, every HTTP route/permission/error combination, all possible audit-write failure points, recount-round limits, or unsupported serialized stock-status mappings. Those remain separate findings/decision gates. No runtime or schema change is made by this evidence reconciliation.

### 5.17 CAP-007 stock-count HTTP mutation boundary follow-up (2026-12-04)

The existing `WmsStockCountPackingHttpBoundaryTest` previously proved anonymous denial only for stock-count list and create. The follow-up expands its stock-count slice across the full current mutation surface:
- Anonymous requests to create, plan, start, add line, record result, submit, review line, approve and cancel all return 401 without invoking the service.
- Authenticated requests forward the exact resolved `WmsAuthenticatedPrincipal` and command DTOs to each corresponding service method.
- An application-layer permission denial from each mutation service method maps to HTTP 403.
- Invalid create/add-line/result DTOs return HTTP 400 before any service interaction.

**Evidence boundary:** these are `@WebMvcTest` tests with mocked application services. They prove HTTP adapter, validation and error translation only. The MySQL lifecycle, tenant, freeze, serial, recount, approval, posting and concurrency evidence remains in `WmsStockCountMySqlIntegrationTest`; the HTTP tests do not replace persisted permission or transaction evidence. No route contract or runtime behavior is changed.


## 5.18 Mainline source/test revalidation — 2026-12-05

**Exact source baseline:** `02f3f73523d960c1cf781d82b9873140d627241c` (PR #544). The recursive tree contains 231 production Java files, 170 Java test files, 37 Flyway migrations, 132 files under `docs/` (130 Markdown), 21 production controllers and 145 source mapping annotations in the CAP-010 inventory.

This revalidation reads production source and tests before using docs as a comparison. It does not convert source presence into completion:

- **Tenant MFA:** enrollment and persistence foundations are real, including TOTP, reauthentication grants, recovery-code digest persistence, replay protection and MySQL challenge/proof storage tests. No HTTP controller, step-up proof orchestrator/consumer, recovery user flow or C1 action-time enforcement was found. `WmsTenantPermissionRiskRegistry` fresh-MFA metadata is not consumed by the tenant authorization/action path.
- **Tenant isolation:** current membership/permission resolution is database-backed. MySQL tests cover key inbound, putaway, outbound, picking, packing, shipping, transfer, stock-count, replenishment, inventory and reporting boundaries. PR #536 merged authenticated C1 HTTP boundary evidence for picking/putaway/shipping/adjustment; PR #537 merged reporting A/B MySQL coverage. The full runtime route-to-query matrix remains IN PROGRESS.
- **Support grants:** the `TENANT_METADATA_READ` consumer is wired to a platform route and rechecks current permission, exact tenant/scope, grant expiry/revocation, recent MFA and audit. This is not general impersonation.
- **Platform administration:** the platform controller now has 12 route methods. Platform credential-authentication, JWT, TOTP, secret encryption, login-throttle adapter and bootstrap-token foundations exist, but there is no complete platform login/MFA/bootstrap flow, no operator create/invite route and no platform tenant-create route. Tenant provisioning remains command-runner/service based.
- **Inventory lifecycle:** reservation has reserve/consume but no release. Outbound allocation has no request/idempotency key, so duplicate client retry can add allocation/reservation effects. Shipment/receiving/putaway cancellation and compensation are incomplete. Manual adjustment has MySQL evidence inside `WmsStockCountMySqlIntegrationTest`; current SoD rule is creator different from approver and poster, while approver may also post. Post-posting adjustment reversal remains absent.
- **API maturity:** selected endpoints have page/size support; many workflow lists remain fixed-limit bare arrays. WMS error advice does not explicitly map unsupported methods to 405; dual WMS/platform advice precedence requires an integrated test with both JWT configurations enabled. No runtime OpenAPI generator or Actuator dependency was found in `pom.xml`.
- **Temporal/worker:** tenant IANA timezone validation and tenant-local business-date helper exist. Several schedule DTOs still use timezone-free `LocalDateTime`; replenishment planning is API-invoked rather than scheduled. The email outbox is the only production `@Scheduled` worker found.
- **CI:** PR #539 prevents immediate retry after SMTP acceptance when the SENT database transition fails; stale-lease recovery can still duplicate delivery, so semantics remain at-least-once. PR #544 merged adversarial tags for Argon2 benchmark/concurrency tests and raised Backend CI timeout to 60 minutes. Those probes still require explicit `wms.argon2.benchmark=true` and `wms.argon2.concurrency=true` system properties; ordinary CI does not run them without those flags. Mainline Backend CI, CodeQL and dependency submission passed for this commit.

PR #530 was closed without merge; PR #536 and #537 are mainline evidence, and PR #544 is the current source checkpoint. See [Backend Source and Test Audit (2026-12-05)](backend-source-test-audit-2026-12-05.md) and [Backend Documentation Reconciliation (2026-12-05)](backend-documentation-reconciliation-2026-12-05.md).


## 5.19 Assignment enforcement revalidation — 2026-12-05

A source comparison across picking, packing, putaway and replenishment found that putaway already enforces hard assignee binding, while replenishment does not:

- `WmsPickingManagementService` checks `assigned_to_membership_id` against the current membership in both start and confirm.
- `WmsPackingManagementService` checks the assigned membership before start and package/session operations.
- `WmsPutawayManagementService.assign` sets status ASSIGNED; `start` requires ASSIGNED and the current membership to equal `assigned_to_membership_id`; `confirm` repeats the assignee check. The source therefore matches READY → ASSIGNED → IN_PROGRESS and assignee-only execution.
- `WmsReplenishmentTaskService.assign` sets status ASSIGNED and records the assignee, but start/confirm do not compare the current membership to the assignee.

The putaway MySQL suite exercises successful same-assignee execution but has no explicit wrong-assignee denial/no-side-effect regression. Replenishment has the same missing negative regression plus a real source-level enforcement gap. For replenishment, decide whether assignment is a hard executor boundary or informational with an explicit supervisor override; if hard binding is selected, enforce it in start/confirm and add wrong-assignee MySQL denial/no-side-effect tests. For putaway, add the regression test only; no implementation change is currently indicated by source.
