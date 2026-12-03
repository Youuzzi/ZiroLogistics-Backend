# WMS Tenant Route-to-Service Inventory — 2026-11-29

**Status:** Historical 2026-11-29 controller inventory; service-to-query trace was still in progress at that checkpoint. The later CAP-010 source audit records 21 production controller files and 145 mapping annotations. This 20-controller/132-mapping inventory is not current and is not a tenant-isolation certification.
**Source:** WMS source checkpoint `3491613f5d8f0596ee6b435359bd5d9ae259bbb5` (after #445, #446 and #448; docs-only merges followed).
**Purpose:** Establish a current, reproducible route inventory before deeper SQL and worker verification.

## 1. Inventory result

At the historical 2026-11-29 checkpoint, the WMS source tree contained **20 HTTP controller classes and 132 mapping annotations**. See CAP-010 for the later 21-controller/145-mapping source inventory. The prior security baseline's 19-controller count is stale; the additional separately inventoried surface includes the password-change controller. The inventory-master-data controller contributes 21 mappings. The 132 count is the sum of source mapping annotations in the table, not a claim that every mapping has been tested or that all runtime routes have been enumerated from Spring's effective mapping registry.

The WMS servlet security chain is catch-all (`/**`). When JWT is enabled, requests require authentication except the explicitly configured authentication/acceptance routes. When JWT is disabled or missing, the fallback chain denies all requests. This is a useful perimeter control, but it does not replace operation-level permission checks or tenant-scoped data access.

## 2. Controller-to-service inventory

| # | Controller | Route family / API area | Application service(s) wired | Mapping count | Existing isolation evidence / current limitation |
|---:|---|---|---|---:|---|
| 1 | `WmsInventoryAdjustmentController` | `/tenants/current/inventory-adjustments`, stock-count adjustment | `WmsInventoryAdjustmentService` | 8 | Selected adjustment boundary evidence is referenced by the cross-tenant audit; every transition and nested stock-count reference still needs trace. |
| 2 | `WmsRoleManagementController` | `/tenants/current/roles`, permissions, membership-role assignments | `WmsRoleManagementService` | 9 | Service-level tenant mismatch and missing-permission tests exist; not a MySQL A/B proof for every route. |
| 3 | `WmsInvitationController` | `/invitations` | `WmsTenantInvitationService`, `WmsInvitationAcceptanceService` | 3 | No route-wide tenant A/B evidence established by this inventory; inspect invitation creation, acceptance selectors, token binding and membership creation. |
| 4 | `WmsInboundReceivingController` | `/tenants/current/inbound-receipts` | `WmsInboundReceivingService` | 5 | MySQL A/B coverage exists for receipt/detail and foreign warehouse, supplier, location, item and receipt references; not every route branch. |
| 5 | `WmsInventoryController` | `/tenants/current/inventory` | `WmsInventoryPostingService`, `WmsInventoryQueryService` | 3 | MySQL posting and inventory projection tests cover selected foreign/mixed references and tenant-scoped reads; each query and posting variant still needs tracing. |
| 6 | `WmsInventoryMasterDataController` | `/tenants/current/uoms`, item categories, items, identifiers, UOM conversions, lots | `WmsInventoryMasterDataService` | 21 | Prior source review found tenant predicates on sampled category/item/identifier/lot paths; all list/search/detail/update/status/nested routes remain to be checked individually. |
| 7 | `WmsOutboundShipmentController` | `/tenants/current/outbound-shipments` | `WmsOutboundShipmentService` | 6 | MySQL A/B coverage exists for shipment and nested fulfillment resources; allocation bulk IDs and every transition need explicit trace. |
| 8 | `WmsPackingManagementController` | `/tenants/current/packing-sessions` | `WmsPackingManagementService` | 9 | MySQL A/B coverage exists for selected session/nested resources; package, package-line and serial ownership plus concurrent transitions remain in scope. |
| 9 | `WmsPickingManagementController` | `/tenants/current/picking-tasks` | `WmsPickingManagementService` | 6 | MySQL A/B coverage exists for selected task/nested fulfillment paths; mixed serial IDs, line confirmation and concurrency need separate evidence. |
| 10 | `WmsPutawayManagementController` | `/tenants/current/putaway-tasks` | `WmsPutawayManagementService` | 7 | MySQL A/B test covers foreign task and nested line read; create/assign/start/confirm and foreign location/item references need route-specific trace. |
| 11 | `WmsReplenishmentPlanningController` | `/tenants/current/replenishment-rules` | `WmsReplenishmentPlanningService` | 6 | Existing tests cover selected planning/manual-task tenant boundaries; rule CRUD, planning and nested source references need complete trace. |
| 12 | `WmsReplenishmentTaskController` | `/tenants/current/replenishment-tasks`, confirmations | `WmsReplenishmentTaskService` | 9 | Existing task tenant-boundary coverage is documented; release/assign/start/confirm/cancel/reverse require individual verification. |
| 13 | `WmsOperationalReportingController` | `/tenants/current/reports/operational-summary` | `WmsOperationalReportingService` | 1 | MySQL A/B inventory summary test exists; seven workflow queries and every filter are not equivalent to full reporting certification. |
| 14 | `WmsAuthenticationController` | `/auth` credentials, tenant selection, password reset, email verification | `WmsCredentialAuthenticationService`, `WmsPasswordManagementService`, `WmsEmailVerificationService`, JWT service | 6 | Security-critical identity boundary; verify user+membership binding, token-purpose separation, enumeration resistance and state changes. No route-wide tenant isolation claim. |
| 15 | `WmsPasswordChangeController` | `/auth/password-changes` | `WmsPasswordManagementService` | 1 | Reauthentication integration exists in service path; verify current membership/principal binding and HTTP-level negative cases. |
| 16 | `WmsShippingManagementController` | `/tenants/current/shipping` | `WmsShippingManagementService` | 3 | Source review and MySQL workflow evidence cover selected tenant predicates; ship transition, package/session/serial references and audit rollback need tests. |
| 17 | `WmsStockCountManagementController` | `/tenants/current/stock-counts` | `WmsStockCountManagementService` | 11 | MySQL A/B list/detail/workflow-command regression is documented as merged; line, bulk location, approval separation and adjustment linkage still have bounded coverage. |
| 18 | `WmsTenantProfileController` | `/tenants/current/profile` | `WmsTenantProfileService` | 2 | MySQL test rejects forged cross-tenant principal; verify all profile read/update and locale/timezone/currency fields. |
| 19 | `WmsInterWarehouseTransferController` | `/tenants/current/stock-transfers` | `WmsInterWarehouseTransferService` | 6 | MySQL A/B transfer read/create evidence exists; release/dispatch/receive and all warehouse/location/item/lot nested references need transition-level proof. |
| 20 | `WmsWarehouseController` | `/tenants/current/warehouses`, nested locations | `WmsWarehouseManagementService` | 10 | MySQL A/B warehouse list/detail and foreign-parent location evidence exists; every location update/status and parent-child combination remains to be traced. |

Mapping counts above are derived from the `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, and `@DeleteMapping` annotations found in each controller file. Route prefixes are abbreviated by omitting the common `/api/wms/v1` prefix where applicable.

## 3. What is verified and what is not

### Verified at this inventory stage
- All 20 controller source files were enumerated from the current source tree.
- Each controller's directly injected application service(s) were identified.
- Each controller's mapping annotation count was recorded.
- The WMS catch-all security-chain behavior was inspected.
- Existing cross-tenant evidence was cross-checked against the current audit documents.
- PR #437 is merged and adds MySQL 8.4 coverage rejecting tenant-B membership assignment to tenant-A picking tasks and packing sessions, with no status, assignee or audit side effects. PR #448 adds a separate MySQL 8.4 regression proving a mixed tenant-A/tenant-B serial list is rejected during picking confirmation without confirmation, ledger, audit, serial-allocation, task/shipment-state, reservation, or on-hand side effects. PR #445 adds MySQL-backed foreign-tenant barcode lookup and nested item lot/UOM-conversion read rejection. These close only the named cases.

### Not yet verified
- Every route's exact method signature, request DTO identifiers, and principal propagation.
- Every service method called by every route.
- Every SQL statement, repository method, table, join and tenant predicate reached.
- Parent-child ownership when parent and child IDs are both caller-controlled.
- Bulk/mixed-tenant identifier atomicity for every endpoint.
- Search, pagination, count, export and report filters.
- Worker/scheduler/command paths and their explicit tenant identity.
- HTTP-level A/B tests for every route and state transition.

## 4. Highest-priority trace slices

| Priority | Slice | Why it is next | Required evidence |
|---|---|---|---|
| P0 | Identity and invitation | Auth selectors, token-purpose boundaries and account/membership lifecycle can cross tenant boundaries before a tenant principal exists. | HTTP negative tests for foreign user's membership selector, invalid/inactive membership, token reuse/purpose mismatch, and no side effects. |
| P0 | Inventory master data nested resources | 21 mappings include item/category/identifier/UOM/lot parent-child relationships. | Continue route-to-query and HTTP-boundary verification; MySQL tests cover selected foreign parent/child references, but not every mapping or concurrency path. |
| P0 | Adjustment and stock count integration | Approval/posting can affect ledger and inventory state. | Foreign count/adjustment IDs, actor separation, tenant-bound state transition and rollback/audit assertions. |
| P1 | Putaway and replenishment | Task transitions use multiple warehouse/location/item/lot references. | MySQL negative tests for mixed tenant references on create/confirm/reverse. |
| P1 | Warehouse/location | Parent-child location tree and status changes. | MySQL tests for foreign parent, child, cycle validation and update/status operations. |
| P1 | Reporting | Read-only paths can leak cross-tenant aggregates through joins/filters. | Per-query tenant predicates and MySQL A/B coverage for each workflow summary. |

## 5. Next audit protocol

For each mapping, create one trace row with:
1. HTTP method + full path + controller method.
2. Request/path/query identifiers and bulk collections.
3. Principal source and membership/tenant resolution.
4. Exact permission code and denial point.
5. Service method and all downstream service calls.
6. SQL/repository references, tenant-owned tables and parent/child join constraints.
7. Existing test class/method and evidence type.
8. Missing negative case, severity, and remediation decision.

Evidence labels:
- **MySQL integration verified** — actual MySQL/Testcontainers query behavior exercised.
- **HTTP boundary verified** — HTTP authentication, authorization and principal forwarding exercised.
- **Service boundary verified** — service or selected SQL predicate tested, not necessarily against MySQL.
- **Source reviewed** — code inspected without runtime proof.
- **Not covered** — no adequate evidence found.

Do not mark a route complete based only on its controller or service test class existing. A route is only closed when its relevant read/write/nested/bulk paths have evidence appropriate to their risk.

## 6. Related evidence
- `docs/audits/cross-tenant-verification.md`
- `docs/audits/tenant-isolation-route-to-query-verification-plan.md`
- `docs/audits/tenant-isolation-review-2026-11-27.md`
- `docs/audits/outbound-tenant-isolation-review-2026-11-27.md`
- `docs/security/tenant-isolation-and-authorization.md`


## 7. Mainline evidence refresh — 2026-11-30

| PR | Mainline evidence | Boundary |
|---|---|---|
| #445 | Foreign-tenant barcode lookup and nested item lot/UOM-conversion reads are rejected with non-disclosing behavior; tenant-B data remains intact | MySQL 8.4/Testcontainers; selected inventory master-data read paths only |
| #448 | Mixed-tenant serial IDs are rejected during picking confirmation with workflow, ledger, audit, allocation and quantity state unchanged | MySQL 8.4/Testcontainers; one picking confirmation path only |
| #446 | Platform API generic error fallback and explicit MVC 400/405/415 mappings | Platform API error handling; not a tenant-isolation test |

The 20-controller/132-annotation inventory is still the last enumerated route count, not a fresh Spring runtime mapping registry dump. Recount after any controller changes and do not infer effective routes from annotation totals alone.
