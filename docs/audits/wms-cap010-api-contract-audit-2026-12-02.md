# CAP-010 — API Contract, Pagination and Temporal Semantics Audit

**Date:** 2026-12-02
**Status:** IN PROGRESS — documentation baseline reviewed; controller/DTO/query trace and runtime contract verification remain open.
**Scope:** WMS v1 HTTP method/path contracts, request/response DTOs, error mapping, collection bounds, idempotency/version semantics, and temporal interpretation.

## Executive result

The repository has an API-family reference and a historical HTTP-semantics audit, but neither is a complete, current, endpoint-by-endpoint contract. The API reference explicitly describes itself as compatibility-oriented and says the family list is not a complete method/path/schema listing. The historical HTTP audit is tied to an older baseline and requires revalidation against current controllers and tests.

This CAP is an audit, not an authorization to change v1 compatibility, introduce a universal response envelope, convert success codes, or reinterpret existing timestamps.

## 1. Evidence reviewed

- `docs/api/wms-api-v1-reference.md` and `docs/api/api-request-response-contract.md` — public v1 compatibility, DTO and time-field notes.
- `docs/api/http-api-semantics.md` — historical status/error/request-limit/idempotency semantics; its recorded baseline is historical and must be refreshed.
- `docs/audits/tenant-route-controller-inventory-2026-11-29.md` — prior 20-controller/132-annotation inventory, compared with the current 21/145 source count below.
- `docs/audits/wms-v1-collection-pagination-audit-2026-11-28.md`, `docs/audits/temporal-field-and-worker-inventory.md`, `docs/audits/tenant-locale-and-temporal-data-policy-audit.md`, and `docs/audits/temporal-consistency-implementation-plan.md` — pagination and temporal baselines rechecked against current source.
- `docs/security/platform-http-api-v1-contract.md` — platform route and target error contract, reconciled against the current platform controller/advice.
- Current controller, application-service, exception-advice, MockMvc and MySQL Testcontainers sources across identity, platform, master data, inventory and operational workflow route families.

The documents are evidence of the recorded audit state, not proof that every statement still matches current `main`.

### 1.1 Current controller source inventory (2026-12-02)

A fresh recursive source-tree inspection of `main` found 21 production files named `*Controller.java`. All 21 were inspected for method-level `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, and `@DeleteMapping` annotations.

| Controller | Mapping annotations |
|---|---:|
| `WmsInventoryAdjustmentController` | 8 |
| `WmsRoleManagementController` | 9 |
| `WmsInvitationController` | 3 |
| `WmsInboundReceivingController` | 5 |
| `WmsInventoryController` | 3 |
| `WmsInventoryMasterDataController` | 21 |
| `WmsOutboundShipmentController` | 6 |
| `WmsPackingManagementController` | 10 |
| `WmsPickingManagementController` | 6 |
| `PlatformControlPlaneController` | 12 |
| `WmsPutawayManagementController` | 7 |
| `WmsReplenishmentPlanningController` | 6 |
| `WmsReplenishmentTaskController` | 9 |
| `WmsOperationalReportingController` | 1 |
| `WmsAuthenticationController` | 6 |
| `WmsPasswordChangeController` | 1 |
| `WmsShippingManagementController` | 3 |
| `WmsStockCountManagementController` | 11 |
| `WmsTenantProfileController` | 2 |
| `WmsInterWarehouseTransferController` | 6 |
| `WmsWarehouseController` | 10 |
| **Total** | **145** |

This differs from the historical inventory (20 controllers / 132 annotations): current source has one additional controller and 13 additional method-mapping annotations. The source-to-route trace now records controller prefixes, method paths, request contracts, service permissions and available test evidence across all 21 controller families. This is still a source annotation count, not a Spring runtime mapping dump: conditional/profile-gated activation, composed annotations, and complete effective runtime paths remain to be verified.

## 2. Confirmed documentation-level gaps

### API method/path/DTO contract
- The public API reference still does not provide one consolidated method/path/DTO/permission/response/error matrix.
- The CAP-010 audit now traces source-level routes for all 21 controllers, but not every route through SQL, persistence, runtime security filters and endpoint-specific HTTP tests.
- The v1 response shape is intentionally heterogeneous. A universal response wrapper or blanket 201 conversion would be a compatibility change and is out of scope for routine cleanup.

### Pagination and collection bounds
- The current-source pagination matrix now distinguishes inventory page objects, opt-in item/warehouse/location page objects, bare-array role/transfer pages, platform page objects, and fixed-cap operational/master-data arrays.
- Deep verification of every count predicate, filter, stable ordering, offset boundary, truncation behavior and response metadata remains outstanding.
- No generic pagination contract should be imposed until each route's existing clients and query semantics are traced.

### Temporal semantics
- The current source trace identifies inbound `expectedAt`, outbound `scheduledAt`, putaway `plannedAt`, and transfer `scheduledAt` as timezone-free `LocalDateTime` values persisted to `DATETIME(6)`, plus platform `expiresAtUtc` as a separate UTC-named `LocalDateTime`.
- Tenant-local schedule/DST policy and the precise UTC wire contract for platform role expiry remain unresolved.
- Frontend clients must not silently treat these values as UTC instants. Any contract change requires an explicit compatibility decision and temporal migration/worker impact review.

### Errors and idempotency
- Current source confirms distinct WMS and platform error advice/envelopes; endpoint-specific exception-to-status behavior still needs HTTP proof.
- Idempotency is command-specific; POST does not imply idempotency. Putaway, picking, transfer, inventory posting and replenishment do not all share the same duplicate/replay behavior.
- Key scope, changed-payload behavior, replay response, concurrency and retention must be recorded per mutation; route behavior must not be inferred from advice source alone.

### 2.1 Source-to-route trace — authentication and inventory (2026-12-02)

The following entries are source-traced from current `main`. Unless explicitly stated, success status is Spring's default for the controller return type (200); the HTTP tests below are the evidence boundary, not a claim that every branch is covered.

#### Authentication — `WmsAuthenticationController`

Controller prefix: `/api/wms/v1/auth`. It is restricted to profile `wms`, servlet applications, and `WmsPublicAuthEndpointsEnabledCondition`. These endpoints are intentionally public-action flows; do not infer that the rest of the API is anonymous.

| Method + path | Request contract | Response / status | Application boundary | Evidence |
|---|---|---|---|---|
| `POST /credentials` | `email` required, email format, max 254; `password` required, max 128 | `tenantSelectionToken`, selectable `memberships[]`; 200 | `WmsCredentialAuthenticationService.authenticate(email,password,remoteAddr,X-Forwarded-For)` | HTTP test verifies socket peer and forwarded header are passed to service |
| `POST /tenant-selection` | `tenantSelectionToken` required max 8192; `membershipPublicId` required max 36 | `accessToken`, `tokenType=Bearer`; 200 | Dedicated tenant-selection decoder; requires `token_use=tenant_selection`, subject and credential-version claim before issuing access token | HTTP test verifies valid token exchange; invalid token maps to generic 401 |
| `POST /password-reset-requests` | Email request (max 254) | `accepted:boolean`; 200 | `WmsPasswordManagementService.requestPasswordReset` | HTTP test verifies generic accepted response |
| `POST /password-resets` | `actionToken` required max 512; `newPassword` required max 128 | Empty body; 204 | `WmsPasswordManagementService.completePasswordReset` | HTTP test verifies 204 and exact action-token/new-password forwarding to the service |
| `POST /email-verification-requests` | Email request (max 254) | `accepted:boolean`; 200 | `WmsEmailVerificationService.requestEmailVerification` | HTTP test verifies generic accepted response and exact email forwarding |
| `POST /email-verifications` | `actionToken` required max 512 | Empty body; 204 | `WmsEmailVerificationService.completeEmailVerification` | HTTP test verifies 204 and exact action-token forwarding to the service |

The current `WmsAuthenticationControllerHttpTest` covers all six public-auth routes: credential login, tenant selection, password-reset request/completion, and email-verification request/completion. It also verifies generic 401 behavior for an invalid tenant-selection JWT. The tests use mocked application services and therefore prove HTTP binding, validation/serialization, status and delegation—not persisted token expiry/replay/consumption or the complete identity lifecycle. Credential login returns a tenant-selection token plus selectable memberships; access-token issuance is a separate exchange and is bound to the membership public ID supplied with the validated selection token.

#### Inventory — `WmsInventoryController`

Controller prefix: `/api/wms/v1/tenants/current/inventory`, restricted to profile `wms`, `WmsHttpApiEnabledCondition`, and servlet applications. The controller extracts a `WmsAuthenticatedPrincipal` from Spring Authentication and passes it to the application service; effective permission enforcement is in the service, not expressed as controller annotations.

| Method + path | Request contract | Response / status | Permission and service | Contract observations |
|---|---|---|---|---|
| `POST /postings` | `requestId:UUID`; `movementType` required max 40; `legs` 1–200; each leg requires warehouse/location/item public IDs (max 36) and quantity >= 0.0001; optional lot/serial/status fields; notes max 1000 | Map: movementGroupId, requestId, movementType, entryCount, entries; 200 | `WMS_INVENTORY_POST`; `WmsInventoryPostingService.post` | Transaction locks active tenant before resolving persisted membership and permission; movement-specific validation and tenant-scoped reference resolution precede balance/ledger writes |
| `GET /balances` | Optional item/warehouse/location public IDs and stockStatus; `page=0`, `size=50` defaults | Page map: content, page, size, totalElements, totalPages; 200 | `WMS_INVENTORY_READ`; `WmsInventoryQueryService.balances` | Service max size 200; stable order `b.id`; stockStatus allowlist: AVAILABLE, QUARANTINED, DAMAGED, EXPIRED, BLOCKED |
| `GET /ledger` | Optional item/warehouse/location public IDs and movementType; `page=0`, `size=50` defaults | Same page-map shape; 200 | `WMS_INVENTORY_LEDGER_READ`; `WmsInventoryQueryService.ledger` | Service max size 200; stable order `occurred_at DESC, id DESC`; movement type is allowlisted |

Inventory query page validation is performed in the service: page >= 0, size 1–200, and page*size must fit the integer offset. The SQL is tenant-scoped and joins related item/warehouse/location rows with tenant consistency. The page response has no explicit `hasNext` or `hasPrevious` fields.

Posting request IDs are not replay-idempotent in the observed implementation. A duplicate key during ledger insertion is converted to an `IllegalStateException` ("Inventory request ID has already been used"), which the WMS exception advice maps to 409 `REQUEST_CONFLICT`. The service returns the original result shape only for a successful new posting; no replay response was found in this trace. This distinction must be preserved in the contract: unique request identity / duplicate rejection is not the same as replay-safe idempotency.

#### Inventory master data — selected routes and pagination

Controller prefix: `/api/wms/v1/tenants/current`; 21 method mappings are registered in the focused `@WebMvcTest` runtime-registry assertion. All these routes require a WMS authenticated principal and pass it to `WmsInventoryMasterDataService`, which resolves persisted membership context and checks operation-specific permissions.

| Method + path | Permission | Contract / behavior |
|---|---|---|
| `GET /uoms?dimension=` | `WMS_UOM_CATALOG_READ` | Optional dimension filter; returns a list |
| `GET /item-categories` | `WMS_ITEM_CATEGORY_READ` | Returns a list |
| `POST /item-categories` | `WMS_ITEM_CATEGORY_MANAGE` | Category code 2–80, name 2–150, optional description max 500 and parent public ID max 36; returns map |
| `PUT /item-categories/{categoryPublicId}` | `WMS_ITEM_CATEGORY_MANAGE` | Requires non-negative `expectedVersion` and nested category request |
| `POST /item-categories/{categoryPublicId}/status` | `WMS_ITEM_CATEGORY_MANAGE` | Requires status and non-negative `expectedVersion` |
| `GET /items` | `WMS_ITEM_READ` | Without page and size returns unpaged list; if either is supplied, defaults missing page to 0 and size to 50; controller bounds page >= 0 and size 1–100 |
| `GET /items/{itemPublicId}` | `WMS_ITEM_READ` | Returns item map |
| `POST /items` | `WMS_ITEM_CREATE` | Item request validates SKU/name, UOM, tracking method, stock/purchasable/sellable flags and minimum stock |
| `PUT /items/{itemPublicId}` | `WMS_ITEM_UPDATE` | Requires non-negative `expectedVersion` and nested item request |
| `POST /items/{itemPublicId}/status` | `WMS_ITEM_STATUS_MANAGE` | Requires status and non-negative `expectedVersion` |
| `GET /items/lookup?identifierType=&value=` | `WMS_ITEM_READ` | Both query parameters required; returns item map |
| `GET /items/{itemPublicId}/identifiers` | `WMS_ITEM_READ` | Returns list |
| `POST /items/{itemPublicId}/identifiers` | `WMS_ITEM_IDENTIFIER_MANAGE` | Identifier type/value required; primary flag required |
| `PUT /items/{itemPublicId}/identifiers/{identifierPublicId}` | `WMS_ITEM_IDENTIFIER_MANAGE` | Updates nested identifier |
| `DELETE /items/{itemPublicId}/identifiers/{identifierPublicId}` | `WMS_ITEM_IDENTIFIER_MANAGE` | Removes nested identifier; void response |
| `GET /items/{itemPublicId}/uom-conversions` | `WMS_ITEM_READ` | Returns list |
| `POST /items/{itemPublicId}/uom-conversions` | `WMS_ITEM_UOM_CONVERSION_MANAGE` | Positive conversion factor, max 8 fractional digits |
| `POST /items/{itemPublicId}/uom-conversions/deactivate` | `WMS_ITEM_UOM_CONVERSION_MANAGE` | Deactivates the specified conversion pair |
| `GET /items/{itemPublicId}/lots?status=` | `WMS_LOT_READ` | Optional status filter; returns list |
| `POST /items/{itemPublicId}/lots` | `WMS_LOT_MANAGE` | Lot number required; optional manufacture/received/expiry LocalDate values |
| `POST /items/{itemPublicId}/lots/{lotPublicId}/status` | `WMS_LOT_MANAGE` | Requires status and non-negative expected version |

The controller's item-list maximum and the service's `MAX_PAGE_SIZE` are both 100. The controller rejects sizes outside 1–100 at HTTP binding, and the service independently validates page >= 0, size 1–100, and offset overflow. The two enforcement layers are aligned.

#### Shared error behavior observed

The current WMS exception advice maps authentication failures to 401 `AUTHENTICATION_FAILED`, authorization failures to 403 `ACCESS_DENIED`, not-found to 404 `RESOURCE_NOT_FOUND`, invalid action token and validation/argument failures to 400, unsupported media type to 415, conflict/illegal state/data integrity to 409 `REQUEST_CONFLICT`, and unexpected exceptions to 500 `INTERNAL_ERROR`. The public message is generic and does not expose exception details. These are advice-level mappings; each endpoint's actual path through the advice still requires HTTP evidence.

#### Evidence boundary and remaining work

- `WmsAuthenticationControllerHttpTest` uses mocked application services and exercises all six public-auth routes, including both action-token completion routes. Its evidence is limited to HTTP adapter behavior and service delegation; MySQL/service tests remain responsible for token persistence, expiry, replay, consumption and transaction semantics.
- `WmsInventoryHttpAuthBoundaryTest` verifies the 21 master-data mappings are registered and that selected anonymous requests are denied without invoking mocked services; it also exercises authenticated item lookup and nested lot read forwarding.
- The HTTP boundary test does not establish every authenticated permission denial through persisted membership state. The service-level permission and tenant resolution logic must be paired with service/MySQL evidence for each sensitive route.
- `WmsInventoryPostingMySqlIntegrationTest` is present and wires the real posting/query services; its exact assertions still need route-to-query and request-ID replay/conflict mapping.
- Query-service page-size limit is 200, whereas the item master-data HTTP list is capped at 100. These are different endpoint contracts, not a global pagination rule.
- No complete HTTP success-status matrix or exhaustive DTO/error matrix has yet been established for the 21 master-data routes.


### 2.2 Source-to-route trace — receiving, stock count and inventory adjustment (2026-12-02)

This pass extends the high-impact mutation trace from direct inventory posting into the workflows that legitimately create inventory movements. The controller delegates tenant and permission enforcement to its application service; the permission values below are read from the current service entry points.

#### Inbound receiving — `WmsInboundReceivingController`

Prefix: `/api/wms/v1/tenants/current/inbound-receipts`. Five mappings:

| Method + path | Permission | Request / result contract |
|---|---|---|
| `GET /` | `WMS_INBOUND_RECEIPT_READ` | Returns tenant-scoped receipt list |
| `GET /{receiptPublicId}` | `WMS_INBOUND_RECEIPT_READ` | Returns receipt detail |
| `POST /` | `WMS_INBOUND_RECEIPT_CREATE` | Warehouse, supplier, receiving location and document number required; receipt type required; optional supplier address, external reference, expected-at `LocalDateTime`, notes |
| `POST /{receiptPublicId}/lines` | `WMS_INBOUND_RECEIPT_UPDATE` | Item public ID required; expected quantity > 0 with 4 decimal places; optional notes |
| `POST /{receiptPublicId}/post` | `WMS_INBOUND_RECEIPT_POST` | Requires UUID requestId and 1–200 receipt lines; each line carries line public ID, received/accepted/rejected quantities, optional rejection reason, up to 200 lot allocations and up to 200 serial entries |

The post command delegates accepted quantities to the inventory posting boundary using movement `RECEIPT` and workflow permission `WMS_INBOUND_RECEIPT_POST`. The inventory posting service validates the workflow-permission/movement pairing and applies the same tenant lock, persisted membership check, balance/ledger transaction and duplicate request-ID rejection. Rejected quantities are part of the receiving result but do not become available inventory through the posting legs. A duplicate posting request is conflict-rejected; no replay response was observed.

HTTP boundary evidence: `WmsInboundOutboundHttpAuthBoundaryTest` rejects anonymous receipt list, create and post requests before the mocked receiving service is invoked. Existing MySQL evidence `WmsInboundReceivingMySqlIntegrationTest.inboundReceiptsAndReferencesAreIsolatedAcrossTenants` proves selected A/B tenant isolation for receipt list/detail and foreign warehouse, supplier, location, item and receipt references with unchanged state on rejection. It does not prove authenticated route forwarding for every command, every post/partial/rejection/lot/serial branch or every rollback boundary.

#### Inventory adjustment — `WmsInventoryAdjustmentController`

Prefix: `/api/wms/v1/tenants/current`. Eight mappings:

| Method + path | Permission | Contract |
|---|---|---|
| `GET /inventory-adjustments` | `WMS_INVENTORY_ADJUSTMENT_READ` | Tenant-scoped list |
| `GET /inventory-adjustments/{adjustmentPublicId}` | `WMS_INVENTORY_ADJUSTMENT_READ` | Detail |
| `POST /stock-counts/{countPublicId}/inventory-adjustments` | `WMS_INVENTORY_ADJUSTMENT_CREATE` | Creates adjustment from an approved count; document number required (max 60), optional notes (max 1000) |
| `POST /inventory-adjustments/manual` | `WMS_INVENTORY_ADJUSTMENT_CREATE` | Manual reason-coded adjustment; document number, adjustment type, reason code/description required; 1–200 allocation rows with warehouse/location/item public IDs and quantity |
| `POST /inventory-adjustments/{adjustmentPublicId}/submit` | `WMS_INVENTORY_ADJUSTMENT_SUBMIT` | Submit transition |
| `POST /inventory-adjustments/{adjustmentPublicId}/approve` | `WMS_INVENTORY_ADJUSTMENT_APPROVE` | Approval notes optional, max 1000 |
| `POST /inventory-adjustments/{adjustmentPublicId}/reject` | `WMS_INVENTORY_ADJUSTMENT_REJECT` | Rejection reason required, max 1000 |
| `POST /inventory-adjustments/{adjustmentPublicId}/post` | `WMS_INVENTORY_ADJUSTMENT_POST` | Posts approved adjustment through inventory posting boundary |

The service has a separate `postManual` entry point for approved manual adjustments; posting remains permission-gated and does not bypass active stock-count freezes. Inventory adjustment posting is linked to the underlying adjustment and, where applicable, stock-count context. The direct inventory posting endpoint does not accept adjustment movements; these must use the adjustment workflow.

HTTP boundary evidence: `WmsAdjustmentShippingHttpBoundaryTest` rejects anonymous adjustment list and manual-create requests before the mocked service is invoked. `WmsAdjustmentShippingTenantBoundaryTest` verifies selected foreign adjustment/shipment IDs are tenant-scoped at service level. `WmsStockCountMySqlIntegrationTest` also verifies adjustment read APIs are tenant-scoped. These tests do not yet establish authenticated route forwarding, the full HTTP response/status/error matrix, separation-of-duties for every approval path, or complete rollback/idempotency behavior for each transition.

#### Stock count — `WmsStockCountManagementController`

Prefix: `/api/wms/v1/tenants/current/stock-counts`. Eleven mappings:

| Method + path | Permission | Contract |
|---|---|---|
| `GET /` | `WMS_STOCK_COUNT_READ` | List |
| `GET /{countPublicId}` | `WMS_STOCK_COUNT_READ` | Detail |
| `POST /` | `WMS_STOCK_COUNT_CREATE` | Warehouse, document number, count type/mode required; 1–100 location public IDs; optional notes |
| `POST /{countPublicId}/plan` | `WMS_STOCK_COUNT_PLAN` | Planning transition |
| `POST /{countPublicId}/start` | `WMS_STOCK_COUNT_START` | Starts count / snapshot workflow |
| `POST /{countPublicId}/lines` | `WMS_STOCK_COUNT_RECORD` | Adds line with location/item public IDs, optional lot public ID and stock status |
| `POST /{countPublicId}/lines/{linePublicId}/results` | `WMS_STOCK_COUNT_RECORD` | Records counted quantity (non-negative, 4 decimal places), optional serial IDs (max 500), notes max 1000 |
| `POST /{countPublicId}/submit` | `WMS_STOCK_COUNT_SUBMIT` | Submit transition |
| `POST /{countPublicId}/lines/{linePublicId}/review` | `WMS_STOCK_COUNT_REVIEW` | Reviews a line |
| `POST /{countPublicId}/approve` | `WMS_STOCK_COUNT_APPROVE` | Approves count |
| `POST /{countPublicId}/cancel` | `WMS_STOCK_COUNT_CANCEL` | Cancels count |

The service distinguishes RECORD, REVIEW and APPROVE permissions. Its internal review/approval access snapshot treats either REVIEW or APPROVE as the reviewer capability for the relevant workflow checks; each public transition still resolves its own required permission. Count creation caps selected locations at 100. The service contains explicit plan/start/submit/review/approve/cancel state transitions and count-line/result recording. `WmsStockCountPackingHttpBoundaryTest` rejects anonymous stock-count list/create requests before invoking the mocked service. `WmsStockCountMySqlIntegrationTest` provides stronger service/MySQL evidence for tenant isolation, location freezes, reservation blocking, audit events, blind-count visibility, recount and cross-workflow inventory reconciliation; it is not a full authenticated HTTP contract test.

#### Cross-workflow inventory boundary

- Inbound receipt posting uses `WMS_INBOUND_RECEIPT_POST` with `RECEIPT`.
- Putaway and picking use their own workflow permissions with `TRANSFER`.
- Shipping uses `WMS_SHIPPING_SHIP` with `ISSUE`.
- Replenishment confirmation/reversal use their dedicated workflow permissions with `TRANSFER`.
- Direct `POST /inventory/postings` uses `WMS_INVENTORY_POST`; transfer-dispatch/receipt and adjustment movements are blocked from that generic route and must use their dedicated workflow entry points.

This establishes a meaningful separation between a generic inventory posting capability and workflow-specific posting authority. It is source-level evidence; remaining MySQL/HTTP verification must still establish that every route rejects missing/foreign references without partial ledger, balance, serial, reservation, or audit side effects.


### 2.3 Source-to-route trace — outbound, putaway, picking, shipping and transfer (2026-12-02)

#### Outbound shipment — `WmsOutboundShipmentController`

Prefix: `/api/wms/v1/tenants/current/outbound-shipments`. Six mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_OUTBOUND_SHIPMENT_READ` | Tenant-scoped list |
| `GET /{shipmentPublicId}` | `WMS_OUTBOUND_SHIPMENT_READ` | Detail |
| `POST /` | `WMS_OUTBOUND_SHIPMENT_CREATE` | Warehouse/customer IDs required; optional customer address; document number required; optional external reference, shipment type, notes |
| `POST /{shipmentPublicId}/lines` | `WMS_OUTBOUND_SHIPMENT_UPDATE` | Item public ID and requested quantity > 0 (4 decimal places) |
| `POST /{shipmentPublicId}/lines/{linePublicId}/allocations` | `WMS_OUTBOUND_SHIPMENT_ALLOCATE` | 1–100 allocation rows; each requires location and quantity > 0; optional lot and up to 100 serial IDs |
| `POST /{shipmentPublicId}/release` | `WMS_OUTBOUND_SHIPMENT_RELEASE` | State transition; no request body |

Shipment creation, line addition, allocation and release are separate commands. Allocation and release are not direct inventory posting routes; picking confirmation moves stock to staging using `TRANSFER`, while shipping is the inventory issue boundary. Existing MySQL evidence proves selected cross-tenant shipment/picking/packing reads and foreign warehouse/customer/item rejection without changing state/reservations, plus foreign nested shipment-line and mixed-tenant serial allocation rejection. It does not prove every route transition or every nested identifier combination.

#### Putaway — `WmsPutawayManagementController`

Prefix: `/api/wms/v1/tenants/current/putaway-tasks`. Seven mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_PUTAWAY_READ` | List |
| `GET /{taskPublicId}` | `WMS_PUTAWAY_READ` | Detail |
| `POST /` | `WMS_PUTAWAY_CREATE` | Receipt public ID, task number, 1–200 task lines; each line requires receipt-line and destination-location IDs, planned quantity > 0 (4 decimal places), optional lot, up to 100 serial IDs and notes |
| `POST /{taskPublicId}/ready` | `WMS_PUTAWAY_CREATE` | Marks task ready |
| `POST /{taskPublicId}/assign` | `WMS_PUTAWAY_ASSIGN` | Membership public ID required |
| `POST /{taskPublicId}/start` | `WMS_PUTAWAY_START` | Starts task |
| `POST /{taskPublicId}/lines/{linePublicId}/confirm` | `WMS_PUTAWAY_CONFIRM` | UUID requestId and confirmed quantity > 0 (4 decimal places); optional serial IDs (max 100) and notes |

Confirm delegates to inventory posting with movement `TRANSFER` and workflow permission `WMS_PUTAWAY_CONFIRM`. `WmsPickingPutawayHttpBoundaryTest` rejects anonymous putaway list/create requests before invoking the mocked service. `WmsPutawayManagementMySqlIntegrationTest` provides MySQL evidence for partial confirmation, same-request replay without duplicate movement, changed-quantity reuse rejection, over-confirmation rejection, selected serial movement, foreign task/line denial, and foreign serial rejection without task/audit side effects. It does not establish the full authenticated HTTP status/body contract or every source/destination capacity/race branch.

#### Picking — `WmsPickingManagementController`

Prefix: `/api/wms/v1/tenants/current/picking-tasks`. Six mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_PICKING_READ` | List |
| `GET /{taskPublicId}` | `WMS_PICKING_READ` | Detail |
| `POST /` | `WMS_PICKING_CREATE` | Shipment public ID and task number required; optional priority and notes |
| `POST /{taskPublicId}/assign` | `WMS_PICKING_ASSIGN` | Membership public ID required |
| `POST /{taskPublicId}/start` | `WMS_PICKING_START` | Starts task |
| `POST /{taskPublicId}/lines/{lineNumber}/confirm` | `WMS_PICKING_CONFIRM` | Line number >= 1; UUID requestId; quantity > 0 (4 decimal places); staging location required; optional up to 100 serial IDs and notes |

Picking confirmation posts a paired `TRANSFER` movement from source bucket to staging using the workflow permission `WMS_PICKING_CONFIRM`. `WmsPickingPutawayHttpBoundaryTest` rejects anonymous picking list/create requests before invoking the mocked service. `WmsOutboundShipmentMySqlIntegrationTest` proves reservation consumption and atomic move to staging, selected tenant isolation, rejection of mixed-tenant serial IDs without state change, and duplicate picking request IDs cannot repeat workflow effects. Authenticated picking HTTP status/body and changed-payload retry contract remain open.

#### Shipping — `WmsShippingManagementController`

Prefix: `/api/wms/v1/tenants/current/shipping`. Three mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_SHIPPING_READ` | List |
| `GET /{shipmentPublicId}` | `WMS_SHIPPING_READ` | Detail |
| `POST /{shipmentPublicId}/ship` | `WMS_SHIPPING_SHIP` | UUID requestId; optional carrier partner ID (max 36), tracking number (max 120), notes (max 1000) |

Shipping delegates to inventory posting with movement `ISSUE` and `WMS_SHIPPING_SHIP`. The HTTP request ID is the posting command identity; source review must not be interpreted as proving replay-safe idempotency. `WmsAdjustmentShippingHttpBoundaryTest` rejects anonymous shipping list/ship requests before invoking the mocked service; authenticated ship payload, duplicate request behavior and response mapping remain unverified.

#### Inter-warehouse transfer — `WmsInterWarehouseTransferController`

Prefix: `/api/wms/v1/tenants/current/stock-transfers`. Six mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_TRANSFER_READ` | Optional page/size; bounded page service path |
| `GET /{transferPublicId}` | `WMS_TRANSFER_READ` | Detail |
| `POST /` | `WMS_TRANSFER_CREATE` | UUID requestId; distinct source/destination warehouse IDs; document number and transfer type; 1–200 lines; each line has item, requested quantity > 0 and 1–200 allocations; each allocation has source/destination location, planned quantity > 0, optional lot and up to 200 serial IDs |
| `POST /{transferPublicId}/release` | `WMS_TRANSFER_RELEASE` | UUID requestId |
| `POST /{transferPublicId}/dispatch` | `WMS_TRANSFER_DISPATCH` | UUID requestId and 1–200 allocation quantities > 0; optional serial IDs (max 200) and notes |
| `POST /{transferPublicId}/receive` | `WMS_TRANSFER_RECEIVE` | UUID requestId and 1–200 allocation rows; received/damaged/short quantities are non-negative (4 decimal places), with optional received/damaged/short serial ID lists (max 200 each) |

The existing `WmsInterWarehouseTransferControllerHttpTest` covers anonymous rejection for the collection, bounded pagination forwarding, a stable 400 for size 201, empty transfer-line rejection and zero planned allocation rejection before service invocation. It does not prove authenticated forwarding/validation for release, dispatch and receive individually, nor persisted permission enforcement and full tenant isolation.

#### Route-test evidence matrix for this group

| Controller | Direct HTTP test evidence located | MySQL / service evidence located | Current limit |
|---|---|---|---|
| Outbound shipment | `WmsInboundOutboundHttpAuthBoundaryTest` covers anonymous list/create rejection; PR #533 adds authenticated allocation principal/command forwarding and 403 mapping | `WmsOutboundShipmentMySqlIntegrationTest` | HTTP service is mocked; MySQL covers allocation, reservation, tenant boundaries, release concurrency and workflow effects |
| Putaway | `WmsPickingPutawayHttpBoundaryTest` covers anonymous list/create/confirm rejection, authenticated confirmation principal/command forwarding and 403 mapping | `WmsPutawayManagementMySqlIntegrationTest` | HTTP service is mocked; MySQL covers partial/replayed confirmation, serial movement, over-confirmation and tenant boundaries |
| Picking | `WmsPickingPutawayHttpBoundaryTest` covers anonymous list/create/confirm rejection, authenticated confirmation principal/command forwarding and 403 mapping | `WmsOutboundShipmentMySqlIntegrationTest` | HTTP service is mocked; MySQL covers atomic reservation consumption, serial tenant isolation and duplicate-command rejection |
| Shipping | `WmsAdjustmentShippingHttpBoundaryTest` covers anonymous list/ship rejection; `WmsPickingPutawayHttpBoundaryTest` adds authenticated ship principal/command forwarding and 403 mapping | `WmsOutboundShipmentMySqlIntegrationTest.shippingAuditFailureRollsBackFinalIssueAndShipmentTransition` | HTTP service is mocked; duplicate ship request and authenticated endpoint-to-persistence contract remain open |
| Transfer | `WmsInterWarehouseTransferControllerHttpTest` plus `WmsInterWarehouseTransferHttpAuthBoundaryTest` (all six routes) | Transfer service tests and selected cases in outbound MySQL integration test | HTTP covers anonymous rejection plus selected pagination/body validation; authenticated persisted-permission and full command error mapping remain open |

These combined HTTP boundary tests prove selected anonymous requests are rejected before mocked services are invoked and, for the named C1 commands, authenticated principal forwarding plus service-denial 403 mapping. They do not constitute authenticated endpoint-to-database integration tests or prove persisted permission state, complete request/response contracts, or every route. Add tests only where a concrete route-specific gap is demonstrated.


### 2.4 Request identity, retry and transactional evidence (2026-12-02)

The current MySQL tests demonstrate that `requestId` semantics are workflow-specific. Do not publish or implement a global retry policy based on the UUID field alone.

| Workflow command | Existing evidence | Observed duplicate behavior | Contract status |
|---|---|---|---|
| Direct inventory posting | `WmsInventoryPostingMySqlIntegrationTest.duplicateRequestIdCannotApplyStockTwice`; `WmsInventoryPostingMySqlIntegrationTest.simultaneousDuplicateRequestIdsApplyInventoryMovementOnlyOnce`; `reusingInventoryRequestIdWithDifferentPayloadCannotApplySecondMovement` | Same tenant-scoped requestId yields at most one successful posting; concurrent loser is rejected, and changed-payload reuse throws `IllegalStateException` mapped by WMS advice to 409 | At-most-once / conflict-on-reuse tested; no replay response |
| Inbound receipt post | `WmsInboundReceivingService.post` delegates to `WmsInventoryPostingService.postFromWorkflow` with the client requestId | Reuse follows the generic tenant-scoped inventory request identity and should conflict rather than replay | Source-derived; no receipt-specific duplicate-request test found |
| Putaway confirmation | `WmsPutawayManagementMySqlIntegrationTest.retryingTheSamePutawayRequestReturnsOriginalConfirmationWithoutMovingStockAgain`; `reusingPutawayRequestIdWithDifferentQuantityIsRejectedWithoutAdditionalMovement` | Same command returns original confirmation; same ID with changed quantity is rejected without extra movement | Replay-safe for identical tested command; payload binding tested for quantity difference |
| Picking confirmation | `WmsOutboundShipmentMySqlIntegrationTest.duplicatePickingAndPackingRequestIdsCannotRepeatWorkflowEffects` | Repeated same command throws; ledger and picked quantity remain unchanged | Duplicate rejection, not response replay |
| Packing package-line insertion | `WmsOutboundShipmentMySqlIntegrationTest.duplicatePickingAndPackingRequestIdsCannotRepeatWorkflowEffects` | Reused requestId cannot repeat package-line effects | Duplicate rejection, not response replay |
| Transfer create / release | `WmsInterWarehouseTransferService.recordCommand`; V19 `uk_stock_transfer_commands_request` unique on `(tenant_id, request_id)` | Command identity is recorded before state/audit writes; same tenant requestId reuse conflicts regardless of transfer/command type | Tenant-wide request ID uniqueness is source/schema-confirmed; create/release duplicate HTTP behavior lacks a direct test |
| Transfer dispatch / receive | `WmsOutboundShipmentMySqlIntegrationTest.duplicateDispatchAndReceiptRequestIdsCannotMoveTransferStockTwice` | Repeated dispatch and receive throw; balances and ledger counts remain unchanged | Duplicate rejection, not response replay |
| Replenishment confirmation | `WmsReplenishmentConcurrencyMySqlIntegrationTest.duplicateReplenishmentConfirmationRequestCannotMoveStockTwice` | Reusing the same requestId with a changed quantity throws; source/destination balances, ledger and confirmation count remain unchanged | Duplicate rejection observed for changed payload; identical-payload replay is not established |
| Replenishment reversal | `WmsReplenishmentConcurrencyMySqlIntegrationTest.simultaneousReversalRequestsApplyOriginalConfirmationAtMostOnce`; `WmsReplenishmentPlanningMySqlIntegrationTest.taskLifecycleSupportsPartialConfirmationAndOneTimeAtomicReversal` | Concurrent reversal attempts allow only one reversal; confirmation quantity returns to zero | One-time state/transaction guard tested; requestId replay semantics not established |
| Outbound shipment release | `WmsOutboundShipmentMySqlIntegrationTest.concurrentReleaseRequestsAllowOnlyOneShipmentStateTransition` | Two concurrent release attempts yield exactly one successful transition and one final RELEASED state | Concurrency/state-transition guard tested; no requestId-based replay contract |
| Shipping final issue | `WmsOutboundShipmentMySqlIntegrationTest.shippingAuditFailureRollsBackFinalIssueAndShipmentTransition`; `WmsShippingManagementService.ship` delegates to inventory posting with the client requestId | Audit failure rolls back final issue and shipment transition; requestId reuse follows the generic posting conflict path by source, but a duplicate ship request is not directly tested | Transaction rollback tested; add a shipping-specific duplicate/retry test before promising HTTP behavior |

The tests above are service/MySQL evidence, not proof that each corresponding HTTP route exposes the same status/body mapping. The API contract matrix must keep separate columns for request identity, duplicate handling, replay response, transaction rollback, and HTTP error mapping.

Transfer command IDs are stored in `stock_transfer_commands` under a unique `(tenant_id, request_id)` key, so the namespace is tenant-wide rather than per transfer or per command type. Create, release, dispatch and receive all call `recordCommand`; reusing a requestId for another command on the same tenant conflicts even if the target transfer differs. The dispatch/receive tests prove no duplicate stock movement, but create/release duplicate route outcomes remain untested.

#### Confirmed transactional workflow evidence

- Putaway partial confirmations move stock from receiving to storage incrementally; task and line complete only after the planned quantity has moved. Over-confirmation is rejected without inventory movement.
- Putaway confirmation rejects a foreign tenant line even when the task ID belongs to the caller's tenant; both tenants' balances and confirmation rows remain unchanged.
- Picking consumes reservation and moves stock to staging atomically. The duplicate-command test proves no repeated ledger/picked-quantity effect.
- Transfer supports partial dispatch and partial receipt, including good/damaged/short quantities and serial reconciliation. Duplicate dispatch/receipt commands do not repeat stock movement.
- Replenishment supports partial confirmation and one-time atomic reversal; concurrent reversal is at-most-once, and reusing a confirmation requestId with a changed quantity does not repeat stock movement.
- Outbound release has a concurrent two-request test proving only one state transition.
- Shipping audit failure rolls back the final issue and shipment state transition.

#### Remaining retry-contract gaps

1. Define whether every mutation endpoint is intentionally conflict-on-reuse or replay-safe; do not infer from presence of a UUID.
2. For replay-safe endpoints, define the command fingerprint fields and behavior when the same key is reused with a changed path/body/actor.
3. Add route-level tests for status/body on duplicate and changed-payload requests where HTTP behavior is part of the public contract.
4. Add direct shipping duplicate-request evidence and verify whether a request ID is actually accepted as a client idempotency key or merely a unique posting identity.
5. Inventory generic posting currently has duplicate-key conflict behavior; any future replay behavior requires an explicit compatibility decision and migration-safe persistence contract.


### 2.5 Source-to-route trace — warehouse, replenishment and reporting (2026-12-02)

#### Warehouse and location master data — `WmsWarehouseController`

Prefix: `/api/wms/v1/tenants/current`. Ten mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /warehouses` | `WMS_WAREHOUSE_READ` | Optional page >= 0 and size 1–100; if pagination is omitted, service list returns at most 200 rows ordered by warehouse code |
| `POST /warehouses` | `WMS_WAREHOUSE_CREATE` | Code 2–64, name 2–150, country code exactly 2, timezone max 60; optional address/contact fields |
| `GET /warehouses/{warehousePublicId}` | `WMS_WAREHOUSE_READ` | Detail |
| `PUT /warehouses/{warehousePublicId}` | `WMS_WAREHOUSE_UPDATE` | Non-negative expectedVersion plus nested warehouse request |
| `POST /warehouses/{warehousePublicId}/status` | `WMS_WAREHOUSE_STATUS_MANAGE` | Status max 30 and non-negative expectedVersion |
| `GET /warehouses/{warehousePublicId}/locations` | `WMS_LOCATION_READ` | Optional page >= 0 and size 1–100; service also has an unpaged list path |
| `POST /warehouses/{warehousePublicId}/locations` | `WMS_LOCATION_CREATE` | Code/name/type required; optional parent location, non-negative weight/volume capacity (4 decimals), UOM; pickable/receivable/mixed-SKU/mixed-lot flags and picking/putaway sequences required |
| `GET /warehouses/{warehousePublicId}/locations/{locationPublicId}` | `WMS_LOCATION_READ` | Detail |
| `PUT /warehouses/{warehousePublicId}/locations/{locationPublicId}` | `WMS_LOCATION_UPDATE` | Non-negative expectedVersion plus nested location request |
| `POST /warehouses/{warehousePublicId}/locations/{locationPublicId}/status` | `WMS_LOCATION_STATUS_MANAGE` | Status and expectedVersion |

Warehouse and location updates use optimistic version checks. The HTTP controller caps page size at 100; the service's unpaged warehouse query is a separate capped list path (LIMIT 200), not the paginated contract. Existing `WmsWarehouseControllerHttpTest` covers selected authentication, validation and principal-forwarding boundaries. Existing `WmsWarehouseTenantIsolationMySqlIntegrationTest.warehouseListAndDetailAreTenantScopedAndForeignLocationParentIsRejected` proves selected list/detail tenant isolation and foreign parent rejection; a complete route-by-route HTTP and MySQL matrix is not established.

#### Replenishment rules — `WmsReplenishmentPlanningController`

Prefix: `/api/wms/v1/tenants/current/replenishment-rules`. Six mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_REPLENISHMENT_READ` | List |
| `GET /{rulePublicId}` | `WMS_REPLENISHMENT_READ` | Detail |
| `POST /` | `WMS_REPLENISHMENT_RULE_MANAGE` | Warehouse/item/source/destination location IDs, rule name/type required; minimumQty >= 0, replenishToQty > 0, optional maximumReplenishmentQty > 0, priority and notes |
| `PUT /{rulePublicId}` | `WMS_REPLENISHMENT_RULE_MANAGE` | Version plus nested rule request |
| `POST /{rulePublicId}/deactivate` | `WMS_REPLENISHMENT_RULE_MANAGE` | Version required |
| `POST /{rulePublicId}/plan` | `WMS_REPLENISHMENT_RULE_MANAGE` plus `WMS_REPLENISHMENT_TASK_CREATE` | Optional requestedQty > 0 and notes; MANUAL requires requestedQty, MIN_MAX calculates from rule thresholds and rejects a supplied requestedQty |

Rule scope is tenant-local active warehouse, stock item and distinct source/destination locations in the same warehouse. Update and deactivate use optimistic version checks. Planning locks the tenant and rejects creating another task while the rule already has an open task in DRAFT, READY, ASSIGNED or IN_PROGRESS. These are service-level invariants, not merely DTO validation.

#### Replenishment task and confirmation — `WmsReplenishmentTaskController`

Eight task routes plus one confirmation-reversal route:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /replenishment-tasks` | `WMS_REPLENISHMENT_READ` | List |
| `GET /replenishment-tasks/{taskPublicId}` | `WMS_REPLENISHMENT_READ` | Detail |
| `POST /replenishment-tasks` | `WMS_REPLENISHMENT_TASK_CREATE` | Warehouse ID and 1–100 lines; each line requires item/source/destination IDs and quantity > 0 (4 decimals), optional lot/notes |
| `POST /replenishment-tasks/{taskPublicId}/release` | `WMS_REPLENISHMENT_TASK_RELEASE` | Version required |
| `POST /replenishment-tasks/{taskPublicId}/assign` | `WMS_REPLENISHMENT_TASK_ASSIGN` | Version and assignee membership ID required |
| `POST /replenishment-tasks/{taskPublicId}/start` | `WMS_REPLENISHMENT_TASK_START` | Version required |
| `POST /replenishment-tasks/{taskPublicId}/confirm` | `WMS_REPLENISHMENT_TASK_CONFIRM` | UUID requestId, lineNumber, quantity > 0 (4 decimals), optional serial IDs and notes |
| `POST /replenishment-confirmations/{confirmationPublicId}/reverse` | `WMS_REPLENISHMENT_CONFIRMATION_REVERSE` | UUID requestId and optional notes |

Additional task route: `POST /replenishment-tasks/{taskPublicId}/cancel` requires `WMS_REPLENISHMENT_TASK_CANCEL`, version and a non-empty reason (max 1000). The controller exposes eight task routes plus the separate confirmation-reversal route.

Confirmation moves inventory using `TRANSFER`; serial-tracked confirmations split the request into deterministic per-serial posting request IDs. Confirmation rejects quantities above the remaining planned amount and validates serial identity count against whole-unit quantity. Reversal is explicitly separated by `WMS_REPLENISHMENT_CONFIRMATION_REVERSE`, requires an independent actor from the original confirmation, and rejects an already reversed confirmation. These rules are sensitive to the persisted confirmation and inventory ledger state.

HTTP boundary evidence: `WmsReplenishmentHttpBoundaryTest` rejects anonymous rule/task reads and all seven task mutation/reversal routes before invoking mocked services; it also verifies authenticated task-list principal forwarding and 403 mapping, authenticated forwarding for each mutation/reversal service method, and 403 mapping for every mutation/reversal method when the mocked application service denies access. This is HTTP adapter evidence only: service methods are mocked, so persisted permission evaluation and tenant SQL isolation remain established by the service/MySQL suites, not this test. `WmsReplenishmentPlanningMySqlIntegrationTest` covers min/max and manual planning, one-open-task concurrency under rule lock, persisted permission denial, optimistic-version tenant scope, partial confirmation and one-time atomic reversal, stock-count freeze interaction, over-plan rejection, serial-specific movement/reversal and foreign-tenant resource rejection. `WmsReplenishmentConcurrencyMySqlIntegrationTest` adds concurrency-conflict coverage. Exact HTTP status/body for version conflict, duplicate request ID and reversal rejection still needs route-level proof.

#### Operational reporting — `WmsOperationalReportingController`

Prefix: `/api/wms/v1/tenants/current/reports`. One mapping:

| Method + path | Permission | Response contract |
|---|---|---|
| `GET /operational-summary` | `WMS_OPERATIONAL_REPORT_READ` | `generatedAtUtc`, `statusScope=ALL_TENANT_DOCUMENTS_CURRENT_STATUS`, `inventoryPosition` (onHandQty, reservedQty, availableQty, distinctItemCount, warehousesWithInventoryCount), and `workflowDocumentsByStatus` grouped by workflow source/status |

The service resolves persisted membership and compares user, tenant, membership and public IDs against the authenticated principal before checking the reporting permission. Inventory position is tenant-filtered. Workflow status counts are read from the configured workflow source tables for that tenant. The response is a current-state summary, not a historical as-of report or movement/aging/expiry report. `generatedAtUtc` is read from MySQL `UTC_TIMESTAMP(6)` and converted to an instant.

`WmsOperationalReportingHttpBoundaryTest` rejects anonymous summary requests before invoking the mocked service. Existing `WmsOperationalReportingMySqlTenantIsolationTest.operationalInventorySummaryIncludesOnlyTheAuthenticatedTenantsInventory` proves tenant A's summary excludes tenant B inventory. This does not prove every workflow count source, persisted permission-denial through the real HTTP path, or historical report semantics. The controller exposes no query parameters, pagination or export contract.

#### Replenishment request identity and reversal caveats

- Replenishment confirmation and reversal accept a UUID requestId and persist it on the confirmation row; duplicate-key reuse is converted to a state conflict. No replay response was identified in the service path reviewed.
- Serial-tracked confirmation derives one deterministic inventory-posting UUID per serial from the client request ID and serial identity. This is an internal posting detail; clients should still send one stable requestId for the entire confirmation command.
- Reversal requires an actor different from both the original membership and original user, and only one reversal may reference an original confirmation. The route contract should surface these business conflicts consistently, but dedicated HTTP tests are still missing from the inspected test inventory.


### 2.6 Source-to-route trace — tenant identity, RBAC and platform control plane (2026-12-02)

#### Tenant role and membership RBAC — `WmsRoleManagementController`

Prefix: `/api/wms/v1/tenants/current`. Nine mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /roles?page=0&size=200` | `WMS_ROLE_READ` | Default page 0, size 200; returns tenant role page/list |
| `POST /roles` | `WMS_ROLE_CREATE` | Role code 2–80, role name 2–120, optional description max 255 |
| `PUT /roles/{rolePublicId}` | `WMS_ROLE_UPDATE` | Name/description plus non-negative expectedVersion |
| `POST /roles/{rolePublicId}/deactivate` | `WMS_ROLE_DEACTIVATE` | Non-negative expectedVersion |
| `GET /permissions` | `WMS_PERMISSION_CATALOG_READ` | Tenant permission catalogue |
| `PUT /roles/{rolePublicId}/permissions` | `WMS_ROLE_PERMISSION_MANAGE` | Up to 100 permission codes (each max 120) and expectedVersion |
| `GET /memberships/{membershipPublicId}/roles?page=0&size=200` | `WMS_MEMBERSHIP_ROLE_READ` | Default page 0, size 200 |
| `POST /memberships/{membershipPublicId}/roles/{rolePublicId}` | `WMS_MEMBERSHIP_ROLE_MANAGE` | Assign role; no body |
| `DELETE /memberships/{membershipPublicId}/roles/{rolePublicId}` | `WMS_MEMBERSHIP_ROLE_MANAGE` | Remove role; no body |

Service methods independently resolve the persisted tenant membership and required permission. Role update, deactivation and permission replacement use optimistic versions. The service checks protected owner-role/assignment constraints; route permission alone is not the full RBAC invariant. `WmsRoleManagementHttpAuthBoundaryTest` rejects anonymous requests on all nine role routes before service invocation. `WmsRoleManagementControllerHttpTest` covers default/explicit pagination, page-bound rejection, role-create validation and a generic forbidden response without leaking details. These are mocked HTTP boundaries; persisted RBAC behavior remains service/MySQL evidence.

#### Tenant invitation and acceptance — `WmsInvitationController`

Prefix: `/api/wms/v1/invitations`. Three mappings:

| Method + path | Access | Request / response |
|---|---|---|
| `POST /` | Authenticated WMS principal + `WMS_IDENTITY_MEMBERSHIP_INVITE` | Email required, valid format, max 254; response `accepted=true`, `expiresAt` (200) |
| `POST /acceptances` | Public action-token flow | Action token max 512, full name max 150, password max 128; no body (204) |
| `POST /existing-account-acceptances` | Authenticated WMS principal; identity is taken from the authenticated user, not request body | Action token max 512; no body (204) |

Invitation issuance locks the tenant and serializes resend operations for the same tenant/email, revokes outstanding invitations, and rejects inactive tenants or identities already holding a tenant membership. Acceptance is bound to the invitation token purpose and tenant. Existing-user acceptance must match the authenticated user identity. MySQL evidence `WmsInvitationAcceptanceMySqlIntegrationTest` verifies new-user acceptance creates verified identity and membership atomically, consumes the token, and does not implicitly assign any role; it also covers existing-user identity binding, wrong token purpose, password-reset token misuse, suspended tenant and suspended global user rejection. `WmsInvitationHttpAuthBoundaryTest` covers anonymous issuance/existing-user rejection and the public new-user token-acceptance boundary.

#### Password change — `WmsPasswordChangeController`

Route: `POST /api/wms/v1/auth/password-changes`. Requires authenticated WMS principal; request requires currentPassword and newPassword (each max 128); response is 204. Password change invalidates previously issued access tokens through credential-version change and revokes outstanding password-reset tokens. Existing MySQL evidence includes `WmsPasswordManagementMySqlIntegrationTest.passwordChangeInvalidatesPreviouslyIssuedAccessTokenWithoutWaitingForExpiry` and `passwordChangeRevokesOutstandingResetTokens`. `WmsPasswordChangeControllerHttpTest` verifies the route remains registered when anonymous auth endpoints are disabled and rejects an unauthenticated request with 401. It does not exercise an authenticated password-change payload, service forwarding, validation or the 204 success response.

#### Tenant profile — `WmsTenantProfileController`

Prefix: `/api/wms/v1/tenants/current/profile`. Two mappings:

| Method + path | Permission / access | Request / response |
|---|---|---|
| `GET /` | Authenticated current tenant membership | Tenant profile: publicId, tenantCode, legalName, displayName, status, timezone, defaultCurrency, version |
| `PUT /` | `WMS_TENANT_PROFILE_UPDATE` | legalName max 200, displayName max 150, timezone max 60, three-character defaultCurrency and non-negative expectedVersion; returns updated profile |

Tenant identity is derived from the authenticated principal. The HTTP tests explicitly verify tenant selectors in headers/query/body are ignored and that response data excludes internal tenant/membership/user IDs, password hash and database URL. The MySQL integration test verifies persisted permission denial, forged cross-tenant principal rejection, invalid profile rejection, transactional audit and version increment. This is a comparatively strong HTTP + MySQL evidence pair for the two profile routes.

#### Platform control plane — `PlatformControlPlaneController`

Prefix: `/api/platform/v1`. Twelve mappings. The controller is under profile `wms`; authorization is re-evaluated by platform application services using persisted operator permissions. The controller DTO records do not carry Bean Validation annotations; request shape and policy checks are performed by service-level validation.

| Method + path | Permission / scope | Request / response |
|---|---|---|
| `GET /operators?page=0&size=25&status=` | `PLATFORM_OPERATOR_READ` | Page defaults 0/25; optional status |
| `GET /operators/{operatorPublicId}` | `PLATFORM_OPERATOR_READ` | Operator detail |
| `GET /tenants?page=0&size=25&status=` | `PLATFORM_TENANT_READ` | Page defaults 0/25; optional status |
| `GET /tenants/{tenantPublicId}` | `PLATFORM_TENANT_READ` | Tenant detail |
| `POST /operators/{operatorPublicId}/roles` | `PLATFORM_OPERATOR_ROLE_ASSIGN` | roleCode, reason, operationRef, optional expiresAtUtc; 204 |
| `DELETE /operators/{operatorPublicId}/roles/{roleCode}` | `PLATFORM_OPERATOR_ROLE_ASSIGN` | reason and operationRef; 204 |
| `POST /tenants/{tenantPublicId}/lifecycle-transitions` | Action-specific `PLATFORM_TENANT_SUSPEND`, `PLATFORM_TENANT_REACTIVATE` or `PLATFORM_TENANT_CLOSE` | action, reason, operationRef, confirmation; 200 |
| `POST /support-grants` | `PLATFORM_SUPPORT_GRANT_CREATE` | tenantPublicId, purpose, operationRef, startsAt, expiresAt, scopes; 201 with grantPublicId |
| `POST /support-grants/{grantPublicId}/approve` | `PLATFORM_SUPPORT_GRANT_APPROVE` | reason and operationRef; 204 |
| `POST /support-grants/{grantPublicId}/reject` | `PLATFORM_SUPPORT_GRANT_APPROVE` | reason and operationRef; 204 |
| `POST /support-grants/{grantPublicId}/revoke` | `PLATFORM_SUPPORT_GRANT_REVOKE` | reason and operationRef; 204 |
| `GET /tenants/{tenantPublicId}/support-grants/{grantPublicId}/metadata?operationRef=` | Approved grant scoped to `TENANT_METADATA_READ` | Tenant metadata only; 200 |

Platform role administration requires active, verified actor and target operators; delegation ceiling applies; self-assignment and ordinary assignment/revocation of `PLATFORM_OWNER` are rejected. Tenant lifecycle uses canonical UUID operation references, a required reason and action-specific permission; audit is inserted transactionally only for a newly applied transition. Support grants require a future start, expiry after start and no more than the configured maximum grant window (four hours); requester cannot approve/reject their own grant. Metadata read is scoped through the approved grant and access audit in one transaction; only `TENANT_METADATA_READ` is currently consumed by the metadata reader.

Platform routes are source-traced here, but the current CAP-009 evidence still records platform JWT/login/MFA lifecycle and a complete six-role permission matrix as incomplete. Therefore these routes must not be treated as proof that the platform control plane is deployable or enabled by default. No bootstrap owner account or credentials are created by this audit.

#### Identity/RBAC and platform route evidence gaps

- Tenant role HTTP tests use mocked service boundaries; add persisted permission-denial and side-effect-free HTTP integration coverage for role assignment, permission replacement and owner-role protection.
- Invitation HTTP tests cover key auth boundaries; add full route response/error contracts for invite issuance and token acceptance, including expired/replayed token mapping.
- `WmsPasswordChangeControllerHttpTest` verifies the route remains registered when anonymous auth endpoints are disabled; rejects unauthenticated requests with 401; forwards an authenticated `WmsAuthenticatedPrincipal` and exact current/new password values to the application service with 204; and rejects blank password fields with 400 before service invocation. This is controller/HTTP adapter evidence using a mocked application service. It does not prove persisted password verification, credential-version increment, token invalidation, reset-token revocation or transaction rollback; those remain the responsibility of `WmsPasswordManagementMySqlIntegrationTest` and its related service tests.
- `PlatformControlPlaneHttpSecurityTest` proves unauthenticated 401, tenant-audience rejection, platform-audience access to mocked read boundaries, and tenant-principal rejection on command routes. `PlatformControlPlaneControllerTest` verifies selected 200/201/204 delegation statuses; `PlatformControlPlaneExceptionHandlerTest` verifies selected safe error mappings. These are useful HTTP/controller boundaries but do not prove persisted permission denial through the real application services and MySQL transaction, or end-to-end MFA freshness, support-grant self-approval and audit rollback at the HTTP boundary.
- Platform pagination bounds/defaults and validation/error response schemas need an endpoint-specific contract matrix; controller records currently lack Bean Validation annotations.

### 2.7 Packing — `WmsPackingManagementController`

Prefix: `/api/wms/v1/tenants/current/packing-sessions`. Ten mappings:

| Method + path | Permission | Request / contract |
|---|---|---|
| `GET /` | `WMS_PACKING_READ` | Session list |
| `GET /{sessionPublicId}` | `WMS_PACKING_READ` | Session detail |
| `POST /` | `WMS_PACKING_CREATE` | Shipment public ID and packing number required; optional notes |
| `POST /{sessionPublicId}/ready` | `WMS_PACKING_READY` | Ready transition |
| `POST /{sessionPublicId}/assign` | `WMS_PACKING_ASSIGN` | Membership public ID required |
| `POST /{sessionPublicId}/start` | `WMS_PACKING_START` | Start transition |
| `POST /{sessionPublicId}/packages` | `WMS_PACKING_PACKAGE` | Package number required; optional type, weight > 0 (4 decimals), dimensions > 0 (3 decimals), weight UOM |
| `POST /{sessionPublicId}/packages/{packagePublicId}/lines` | `WMS_PACKING_PACKAGE` | UUID requestId, picking line number >= 1, quantity > 0 (4 decimals), optional up to 100 serial IDs and notes |
| `POST /{sessionPublicId}/packages/{packagePublicId}/seal` | `WMS_PACKING_SEAL` | Seal transition |
| `POST /{sessionPublicId}/complete` | `WMS_PACKING_COMPLETE` | Complete transition |

Packing package-line insertion catches duplicate request UUID and rejects reuse; the current MySQL test `WmsOutboundShipmentMySqlIntegrationTest.duplicatePickingAndPackingRequestIdsCannotRepeatWorkflowEffects` asserts that repeated package-line command does not repeat workflow effects. Packing also requires picked quantities and sealed packages before shipment can become packed, preserves serial traceability, prevents packing the same serial twice, and rejects foreign/cross-session package and serial references without creating package evidence. These are MySQL service-level tests in the outbound integration suite. `WmsStockCountPackingHttpBoundaryTest` rejects anonymous packing list/create requests before invoking the mocked service. HTTP coverage is auth-boundary only; authenticated package/line/seal/complete request and response behavior remains unverified.

The controller exposes a map/list response shape with Spring's default 200 for successful non-void commands. The public contract still needs route-level tests for status/error mapping, request ID reuse, package dimensions/UOM validation and nested parent-child authorization.

### 2.8 Temporal field classification — API DTOs and persistence (2026-12-02)

A fresh source search found four WMS business-scheduling fields and one platform expiry field represented as `LocalDateTime` at the HTTP boundary. The existing API reference mentions inbound expected-at, outbound scheduled-at and transfer scheduled-at, but omits putaway planned-at and the platform role-expiry field.

| API field | Route / DTO | Java type | Persistence / current source behavior | Contract gap |
|---|---|---|---|---|
| `expectedAt` | `POST /inbound-receipts`, `CreateReceiptRequest` | `LocalDateTime` | Bound directly into `inbound_receipts.expected_at DATETIME(6)` | No offset/timezone; tenant-local interpretation and DST policy unspecified |
| `scheduledAt` | `POST /outbound-shipments`, `CreateShipmentRequest` | `LocalDateTime` | Bound directly into `outbound_shipments.scheduled_at DATETIME(6)` | No offset/timezone; tenant-local interpretation and DST policy unspecified |
| `plannedAt` | `POST /putaway-tasks`, `CreateTaskRequest` | `LocalDateTime` | Bound directly into `putaway_tasks.planned_at DATETIME(6)` | Same ambiguity; not currently listed in the public API scheduling limitation |
| `scheduledAt` | `POST /stock-transfers`, `CreateTransferRequest` | `LocalDateTime` | Bound directly into `stock_transfers.scheduled_at DATETIME(6)` | No offset/timezone; tenant-local interpretation and DST policy unspecified |
| `expiresAtUtc` | `POST /api/platform/v1/operators/{operatorPublicId}/roles`, `RoleAssignmentRequest` | `LocalDateTime` | Compared with MySQL `UTC_TIMESTAMP(6)` and bound into `platform_operator_roles.expires_at DATETIME(6)` | Name and comparison imply UTC wall-clock, but JSON value carries no offset and no explicit serializer/parser policy is declared |

The four WMS schedule values are passed directly from request DTO to JDBC insert into timezone-free `DATETIME(6)` columns. The application config and pooled MySQL session UTC setting are important for SQL-generated timestamps, but they do not attach a timezone to these client-supplied wall-clock values. Do not claim that the DB session setting converts or resolves these schedule values.

The platform `expiresAtUtc` field differs from the tenant-local business schedules: the service compares it against `UTC_TIMESTAMP(6)` and stores the value in a UTC-named field. This is evidence of an intended UTC wall-clock convention, but not a full instant contract because the HTTP type remains `LocalDateTime`. The contract should either explicitly document an exact UTC wall-clock wire format and reject offset-bearing inputs, or move to an offset/instant type only through a versioned compatibility decision. No runtime change is proposed in this audit.

#### Date-only and tenant business-date fields

- Inventory lot `manufactureDate`, `receivedDate`, and `expiryDate` use `LocalDate`. These are calendar dates, not instants; validation rejects expiry before manufacture. API documentation should preserve date-only serialization (ISO `YYYY-MM-DD`) without UTC conversion.
- Replenishment task numbering/business date now resolves the tenant's persisted IANA timezone through `WmsTenantBusinessDate.today(timezone, clock)`. `WmsTenantBusinessDateTest.resolvesSameInstantToDifferentTenantLocalBusinessDates` proves that one instant can map to different tenant-local dates (Asia/Jakarta versus Pacific/Auckland). This is a tenant-local date, not an event timestamp.
- Current source calls the shared tenant business-date resolver from both replenishment planning and task services. The older JVM-default `LocalDate.now()` risk is not confirmed in these current paths.

#### Temporal contract conclusions

1. Keep the existing v1 scheduled fields unchanged until an explicit compatibility decision is approved; do not reinterpret them as UTC instants in clients.
2. Extend the documented scheduling limitation to include putaway `plannedAt`.
3. Specify a tenant-local zone-resolution rule for expected/scheduled/planned values, including DST gap rejection, overlap disambiguation, and behavior when tenant timezone changes.
4. Specify the platform `expiresAtUtc` wire format separately from tenant-local schedules; a UTC suffix alone is not an offset-bearing instant.
5. Keep date-only lot fields separate from both instant and local date-time categories.

### 2.9 Pagination and collection-bound inventory (current source, 2026-12-02)

The current controllers expose several incompatible list contracts. A fixed SQL `LIMIT` is a response cap, not pagination: unless the response includes a continuation/total contract, clients cannot discover whether more records exist.

| Endpoint family | Request/default | Enforced bound | Response / continuation |
|---|---|---|---|
| `GET /inventory/balances`, `GET /inventory/ledger` | page=0, size=50 | page >= 0; size 1–200; safe offset | Page object with content/page/size/totalElements/totalPages |
| `GET /items` | Opt-in: if either page or size is supplied, missing page defaults 0 and missing size 50 | page >= 0; size 1–100 | Page object with totals; if neither is supplied, legacy list capped at 500 |
| `GET /warehouses` | Opt-in page/size; missing counterpart defaults 0/50 | page >= 0; size 1–100 | Page object with totals; if neither is supplied, legacy list capped at 200 |
| `GET /warehouses/{warehousePublicId}/locations` | Opt-in page/size; missing counterpart defaults 0/50 | page >= 0; size 1–100 | Page object with totals; if neither is supplied, legacy nested list capped at 500 |
| `GET /roles`, `GET /memberships/{membershipPublicId}/roles` | page=0, size=200 | page >= 0; size 1–200; safe offset | Bare list; no total/hasNext metadata |
| `GET /stock-transfers` | page=0, size=200 | page >= 0; size 1–200; safe offset | Bare list; no total/hasNext metadata |
| Platform `GET /operators`, `GET /tenants` | page=0, size=25; optional status | page 0–1,000,000; size 1–100; status allowlist | Page object with total count and total pages |

#### Fixed-cap operational collections

Current service source retains fixed-limit list reads (generally 200 rows) for inbound receipts, outbound shipments, putaway tasks, picking tasks, packing sessions, shipping queue, stock counts, inventory adjustments, replenishment rules and replenishment tasks. These routes do not accept page/size and return list responses without total/continuation metadata.

Other inventory master-data collection caps include:
- UOM catalogue: 200 rows (optional dimension filter).
- Item categories: 500 rows.
- Legacy item list: 500 rows; opt-in page endpoint is available with maximum page size 100.
- Item identifiers: 200 rows per item.
- Item UOM conversions: 200 rows per item.
- Item lots: 500 rows per item (optional status filter).
- Warehouse list: 200 rows in legacy mode; locations: 500 rows per warehouse in legacy mode.

#### Pagination contract risks

1. Fixed-limit arrays can silently truncate for tenants whose collection exceeds the cap; they have no `hasNext`, cursor, total count or continuation token.
2. Role and transfer endpoints are bounded page reads but return bare arrays; clients cannot know total pages or distinguish a final short page from truncation without issuing another request.
3. Opt-in item/warehouse/location pagination preserves legacy list response shape when page and size are both omitted. Supplying only one pagination parameter switches the response into a page object and defaults the other parameter; this response-shape switch must be explicit in frontend adapters.
4. Page maximums are not global: inventory queries 200, role/transfer 200, platform 100, item/warehouse/location 100. Fixed legacy limits range from 200 to 500.
5. New paginated query methods use endpoint-specific count and ordering logic. Before changing any list contract, verify that count predicates exactly match row filters, orderings are deterministic under ties, tenant predicates cover both query and count, and offset arithmetic cannot overflow.
6. No blanket pagination rollout is authorized by this audit. Choose pagination or cursor semantics per endpoint after considering collection growth, stable ordering, response compatibility and expected client use.

### 2.9.1 Pagination query parity and deterministic ordering (deeper source pass)

The following checks were traced against the current main services (base commit 13b8988d):

| Query family | Count/data predicate parity | Ordering evidence | Remaining limitation |
|---|---|---|---|
| Inventory balances | Count and row query share the same dynamically-built tenant/filter predicate and the same required item/warehouse/location joins. The row query adds only a left join to lots for projection. | `ORDER BY b.id` uses the balance row's unique surrogate key. | Count is currently read as Java `Integer`, unlike several other page queries using `Long`; very large result cardinality can overflow before serialization. |
| Inventory ledger | Count and row query share the same tenant/filter predicate and the same required item/warehouse/location joins. Optional lot/serial/actor joins are projection-only. | `ORDER BY g.occurred_at DESC, g.id DESC` has an explicit unique tie-breaker. | Count is currently read as Java `Integer`; large-history cardinality needs a `Long` contract or a documented ceiling. |
| Items (opt-in page) | Count is tenant-scoped; page query is also tenant-scoped. The inspected page method does not add a request filter that would diverge from the count. | `ORDER BY i.sku, i.id` has a unique tie-breaker. | Legacy array query sorts by SKU and is capped at 500; verify the tenant-unique SKU constraint before relying on SKU-only ordering as deterministic. |
| Warehouses (opt-in page) | Count and page query both constrain `tenant_id` and have no additional request filter. | Page query uses `ORDER BY warehouse_code, id`; legacy array uses `warehouse_code` only. | Confirm the database uniqueness constraint for tenant + warehouse code; legacy ordering itself does not state a tie-breaker. |
| Roles | Tenant predicate is applied to the returned rows; this endpoint does not issue a total-count query. | `ORDER BY is_system_role DESC, role_name, role_code`; role code is intended to be tenant-unique. | Bare-array pages expose no total/has-next metadata; verify uniqueness is enforced by the active schema, not just service pre-check. |
| Stock transfers | Tenant predicate is applied to the returned rows; this endpoint does not issue a total-count query. | `ORDER BY created_at DESC, id DESC` has an explicit unique tie-breaker. | Bare-array pages expose no total/has-next metadata. |

The item, warehouse, role and transfer services also bound page sizes and calculate offsets with widened arithmetic before passing a JDBC offset. Inventory balance/ledger use a bounded page helper with a safe offset check. This establishes source-level input bounds, not a performance guarantee: deep offsets can still become expensive, and no representative EXPLAIN/high-cardinality benchmark is part of this pass.

The master-data fixed caps remain truncation boundaries rather than pagination: UOM 200, categories 500, legacy items 500, identifiers 200 per item, conversions 200 per item, and lots 500 per item. Several are ordered by a natural code/number only; deterministic tie behavior depends on the corresponding tenant-scoped uniqueness constraint. Do not claim a universal deterministic-order guarantee until those constraints and actual query plans have been checked together.

### 2.9.2 Optimistic version contract — source-level evidence

The current source has two distinct mechanisms which must not be conflated:

1. JPA entities `TenantEntity`, `UserEntity`, `TenantMembershipEntity`, and `RoleEntity` declare Hibernate `@Version` fields.
2. Several application services use direct `JdbcTemplate` writes. Those statements do not automatically invoke Hibernate's `@Version` handling; where optimistic concurrency is required, the service must compare the caller's expected version and include the version in the SQL update predicate (or provide an equivalent lock/serialization guarantee).

Verified examples from current source:

| Resource / operation | Version behavior | Evidence boundary |
|---|---|---|
| Tenant profile update | Request requires non-null, non-negative `expectedVersion`; service compares it with the loaded tenant entity version before saving. The entity has JPA `@Version`. | `WmsTenantProfileMySqlIntegrationTest.updatesOnlyCurrentTenantProfileAndWritesTransactionalAuditEvent` verifies a successful update increments version 0→1, then a stale version 0 request throws `WmsTenantProfileConflictException` and does not add a second audit row. This is sequential service/MySQL evidence, not an HTTP stale-status assertion or a concurrent two-writer race test. |
| Warehouse update/status | Request supplies `expectedVersion`; service compares current version and executes tenant/public-ID/version-qualified SQL, incrementing `version` atomically. | Direct JDBC optimistic guard is source-confirmed; route-level stale-version response test remains to be inventoried. |
| Item/category/lot update and status | Services compare current version and use tenant/resource/version-qualified SQL updates which increment version; zero updated rows becomes a version conflict. | Source-confirmed for the inspected update/status methods; do not infer that every nested master-data mutation has the same contract. |
| Role update/deactivate/permission replacement | All three operations acquire the tenant row lock before loading/checking the role version. Update and deactivate use tenant/resource/version-qualified conditional SQL updates; permission replacement checks the expected version under the tenant lock, replaces the grants transactionally, then increments the role version by role ID. | Permission replacement is serialized by the tenant `FOR UPDATE` lock shared by these service operations, rather than by a version predicate on its final increment statement. Verify all role mutation paths consistently acquire that same lock and add concurrent MySQL stale-version tests before treating the full contract as certified. |
| Replenishment task confirmation | SQL transition includes tenant, task ID, expected status and expected version; a row count other than one is a conflict. | Stronger atomic conditional-update pattern; command requestId semantics are separately documented in §2.4. |

The JPA `@Version` declaration alone is not evidence that all SQL writes are optimistic-lock protected. In particular, any direct JDBC mutation of an entity table must be reviewed for explicit version comparison/increment, a documented pessimistic lock, or an intentional non-versioned append-only operation. The API reference should expose `expectedVersion` only on routes that actually require it, and document stale-write conflict semantics without assuming all WMS mutations share one version protocol.
### 2.10 HTTP error advice and response-envelope differences

The current WMS tenant API and platform control-plane API do not share one error envelope.

| API boundary | Advice scope | Status / code mapping | Body shape |
|---|---|---|---|
| WMS tenant HTTP API | `WmsAuthenticationExceptionHandler`, highest precedence, base package `com.zirocraft.zirologistics.wms`, active for profile `wms` when `WmsHttpApiEnabledCondition` is true | 400 `INVALID_REQUEST` or `INVALID_ACTION_TOKEN`; 401 `AUTHENTICATION_FAILED`; 403 `ACCESS_DENIED`; 404 `RESOURCE_NOT_FOUND`; 409 `REQUEST_CONFLICT`; 415 `UNSUPPORTED_MEDIA_TYPE`; 500 `INTERNAL_ERROR` | `{code,message}` |
| Platform control-plane API | `PlatformControlPlaneExceptionHandler`, assignable to `PlatformControlPlaneController`, profile `wms` | 400 `INVALID_REQUEST`; 403 `FORBIDDEN`; 404 `NOT_FOUND`; 405 `METHOD_NOT_ALLOWED`; 409 `CONFLICT`; 415 `UNSUPPORTED_MEDIA_TYPE`; 500 `INTERNAL_ERROR` | `{code,message,correlationId}` |

WMS advice maps `IllegalStateException` and data-integrity violations to 409. Platform advice maps the specific lifecycle-rejection and duplicate-key exceptions to 409; it does not declare a generic `IllegalStateException` handler. Platform authorization failures thrown by the controller/application boundary are mapped to a generic 403 response. These differences are source-confirmed and should not be normalized without an explicit compatibility decision.

Both `WmsSecurityConfiguration` and `PlatformSecurityConfiguration` configure Spring's `BearerTokenAuthenticationEntryPoint` for resource-server authentication. A filter-chain 401 (missing/invalid bearer token, including a tenant-audience token sent to the platform chain) is therefore not the same response path as an exception handled by either `@RestControllerAdvice`. Current HTTP boundary tests assert the 401 status but do not assert a JSON error body for this filter-chain path. Do not promise `{code,message}` or `{code,message,correlationId}` for every 401 until the security entry-point response is explicitly tested and documented.

`WmsApiErrorContractTest` verifies generic MVC-probe mappings for 400, 403, 404, 409 and 500, including redaction; it does not exercise the full set of real workflow routes or the filter-chain 401 body. `PlatformControlPlaneExceptionHandlerTest` verifies selected 400, 405, 409, 415 and 500 envelope paths; it does not establish every platform route's exception mapping. The WMS API reference should state that its MVC-advice error body has no correlationId. The platform API reference should state its distinct advice body and generated correlation ID. Advice unit tests and source inspection alone are not endpoint-level HTTP proof.

### 2.11 Controller registration and security-chain activation

The 21 source controllers do not share one activation condition. Route registration and security-filter-chain activation are separate concerns.

| Controller group | Count | Registration condition | Effective security boundary |
|---|---:|---|---|
| Tenant WMS operational/identity controllers other than public authentication | 19 | `@Profile("wms")`, `@Conditional(WmsHttpApiEnabledCondition)`, servlet web application; condition requires `wms.security.jwt.enabled=true` | WMS security chain is active when the same JWT property is true; all requests require authenticated access except the exact public POST allowlist |
| Public authentication controller | 1 | `@Profile("wms")`, `@Conditional(WmsPublicAuthEndpointsEnabledCondition)`, servlet web application; requires both `wms.security.jwt.enabled=true` and `wms.security.http.auth-endpoints-enabled=true` | Security chain permits only the explicit public POST allowlist; this switch does not make all `/api/wms/**` routes public |
| Platform control-plane controller | 1 | `@Profile("wms")`; controller source has no explicit JWT-property condition | Separate `PlatformSecurityConfiguration` is servlet/profile scoped and conditional on `wms.platform.security.jwt.enabled=true`; it has order 0 and matches `/api/platform/v1/**` |

`WmsPasswordChangeController` uses `WmsHttpApiEnabledCondition`, not the public-auth condition. Its route therefore remains registered and JWT-protected when `wms.security.http.auth-endpoints-enabled=false`; `WmsPasswordChangeControllerHttpTest` explicitly verifies this. Invitation issuance and existing-account acceptance are also protected routes, while only new-user action-token acceptance is in the public POST allowlist.

When the platform JWT chain is enabled, it takes precedence for `/api/platform/v1/**`. The WMS security configuration separately has a catch-all chain: with WMS JWT enabled it requires WMS bearer authentication; with WMS JWT disabled its fallback chain denies all requests. Importantly, `PlatformControlPlaneController` itself is only gated by `@Profile("wms")`, not by the platform JWT property. Therefore, when `wms.security.jwt.enabled=true` but `wms.platform.security.jwt.enabled=false`, platform controller mappings remain registered and requests fall through to the WMS catch-all chain. A valid tenant/WMS token can pass that filter chain; the actual authorization boundary then depends on each platform application service rejecting a non-`PlatformAuthenticatedPrincipal` and checking persisted platform permissions. Source inspection confirms this principal-type guard in `PlatformControlPlaneReadService`, `PlatformOperatorRoleAdministrationService`, `PlatformTenantLifecycleApplicationService`, `PlatformSupportGrantService`, and `PlatformSupportGrantAccessEvaluator` (used by the scoped support metadata read). This is a layered fail-closed service boundary, but it is not equivalent to having the dedicated platform filter chain active, and the exact mixed-property HTTP path is not yet covered by an integration test.

HTTP/property evidence: `WmsHttpSecurityDisabledTest` verifies the WMS chain denies all when WMS JWT is false; `WmsHttpSecurityEnabledTest` verifies the exact public POST allowlist and WMS bearer conversion; `WmsHttpSecurityAuthEndpointsDisabledTest` verifies business routes stay registered/protected while the public credentials route is not registered; `WmsPasswordChangeControllerHttpTest` verifies password change remains registered/protected. `PlatformSecurityFilterChainTest` explicitly runs with platform JWT true and WMS JWT false, proving platform decoder/converter selection and that tenant/unmatched routes are not made public. `PlatformControlPlaneHttpSecurityTest` verifies missing bearer and tenant-audience tokens are rejected, and a platform-audience token reaches a mocked read-service boundary. The mixed property combination `wms.security.jwt.enabled=true` with `wms.platform.security.jwt.enabled=false` is not proven end-to-end for platform routes. Source confirms platform service boundaries reject WMS principals, but a test must prove that a valid tenant token traversing the WMS catch-all chain cannot reach successful platform read or mutation behavior; persisted permission denial through actual HTTP+MySQL is also still missing.

#### Platform/WMS mixed-property security boundary — corrected source finding

| WMS JWT | Platform JWT | Controller registration | Selected HTTP chain for `/api/platform/v1/**` | Source-level expected outcome |
|---|---|---|---|---|
| false | false | Platform controller remains registered under `wms` profile | WMS deny-all catch-all chain | All requests denied by HTTP chain. |
| false | true | Platform controller remains registered under `wms` profile | Dedicated platform chain (`@Order(0)`) | Platform bearer required; tenant/unmatched paths remain denied by the platform test fixture. |
| true | true | Platform controller remains registered under `wms` profile | Dedicated platform chain (`@Order(0)`) | Platform bearer required; WMS catch-all is lower priority. |
| true | false | Platform controller remains registered under `wms` profile | WMS authenticated catch-all chain | WMS bearer may pass HTTP authentication; platform services must reject the WMS principal type and re-check persisted platform permissions. This mixed case lacks end-to-end HTTP+MySQL negative proof. |

The previous shorthand that the WMS catch-all denies all platform requests whenever the platform chain is disabled was too broad. It is true only when WMS JWT is also disabled. With WMS JWT enabled, the catch-all requires authentication rather than denying every request. The service-layer principal-type checks are therefore security-critical for this configuration and must remain mandatory even if a future controller-level authorization layer is added.

The existing `PlatformSupportGrantAccessEvaluatorTest.rejectsMissingPlatformAuthenticationAndMalformedIdentifiers` proves rejection when authentication is absent, but it does not supply a `WmsAuthenticatedPrincipal` as a negative fixture. The read-service, role-administration, lifecycle and support-grant unit tests reviewed here establish positive platform-principal paths and selected permission denials, but do not explicitly prove that a WMS principal is rejected before any permission lookup, SQL, mutation or audit write. Add this principal-type negative case to the service-level test matrix; keep it distinct from persisted permission-denial tests.

Existing effective mapping evidence is limited: `WmsInventoryHttpAuthBoundaryTest.runtimeRegistryExposesAllTwentyOneInventoryMasterDataMappings` inspects Spring's `RequestMappingHandlerMapping` but only for the 21 inventory master-data mappings in a `@WebMvcTest` slice. It is not a full WMS runtime registry and does not verify the 145 method-level annotations across all controllers. No full-runtime route dump has been captured in this audit.
#### Effective-route verification still required

- Capture Spring's actual `RequestMappingHandlerMapping` registry from the full WMS runtime with the intended properties and profile, then compare the normalized method/path set against the 145 source mapping annotations.
- Run a property matrix for WMS JWT off/on, public-auth switch off/on, and platform JWT off/on; assert route registration, selected filter chain, token audience and expected 401/403 behavior.
- Verify the 21-controller source count against the active runtime registry; a source annotation count must not be presented as proof every route is registered or reachable in a given deployment.

### 2.12 Route success status and error-evidence matrix — focused pass (2026-12-02)

This section records only statuses explicitly declared by current controller methods and the exception-advice tests inspected in this pass. A controller return type or advice unit test is source evidence; it is not proof that every route has an HTTP test for its success and failure branches.

#### Platform control-plane success responses

The current `PlatformControlPlaneController` declares these success statuses:

| Route family | Methods | Success status | Response shape |
|---|---|---:|---|
| Operator list/detail | `GET /operators`, `GET /operators/{operatorPublicId}` | 200 | Service-provided object; list query defaults page=0, size=25 |
| Tenant list/detail | `GET /tenants`, `GET /tenants/{tenantPublicId}` | 200 | Service-provided object; list query defaults page=0, size=25 |
| Operator role assignment/revocation | `POST /operators/{id}/roles`, `DELETE /operators/{id}/roles/{roleCode}` | 204 | Empty body |
| Tenant lifecycle transition | `POST /tenants/{id}/lifecycle-transitions` | 200 | Service-provided transition result |
| Support grant request | `POST /support-grants` | 201 | `{grantPublicId}` |
| Support grant approve/reject/revoke | `POST /support-grants/{id}/approve`, `/reject`, `/revoke` | 204 | Empty body |
| Scoped support tenant metadata | `GET /tenants/{tenantId}/support-grants/{grantId}/metadata` | 200 | Typed tenant metadata record |

These are explicit controller response declarations, not an assertion that each success branch has a current HTTP test. In particular, the platform HTTP security test uses mocked service boundaries; it must not be counted as proof of persisted permission checks or transactional success behavior.

#### Advice and filter-chain error evidence

| Boundary | Error case | Expected status/code/body | Evidence actually inspected | Limitation |
|---|---|---|---|---|
| WMS MVC advice | Invalid request / malformed JSON | 400, `INVALID_REQUEST`, `{code,message}` | `WmsApiErrorContractTest.workflowValidationFailureUsesStableBadRequestContract` and `malformedJsonUsesStableBadRequestContract` | Standalone probe controller, not a production route |
| WMS MVC advice | Missing resource | 404, `RESOURCE_NOT_FOUND` | `missingTenantScopedResourceUsesStableNotFoundContract` | Standalone probe |
| WMS MVC advice | Workflow/data conflict | 409, `REQUEST_CONFLICT` | `workflowStateConflictUsesStableConflictContract`, `integrityConflictUsesStableConflictContract` | Standalone probe |
| WMS MVC advice | Access denied | 403, `ACCESS_DENIED` | `accessDeniedUsesStableForbiddenContract` | Standalone probe |
| WMS MVC advice | Unexpected exception | 500, `INTERNAL_ERROR`; generic message, no internal details | `unexpectedFailureDoesNotLeakInternalDetails` | Standalone probe |
| WMS resource-server filter | Missing/invalid bearer | 401 | Security-chain tests assert status | Not produced by MVC advice; JSON body is not asserted |
| Platform MVC advice | Malformed payload / binding | 400, `INVALID_REQUEST`, `{code,message,correlationId}` | `PlatformControlPlaneExceptionHandlerTest.malformedHttpPayloadReturnsBadRequestEnvelope` and `mvcBindingAndContentFailuresHaveSpecificSafeStatuses` | Handler-level test, not a production route |
| Platform MVC advice | Lifecycle/duplicate operation conflict | 409, `CONFLICT`, platform envelope | `lifecycleStateAndIdempotencyConflictsReturnConflictEnvelope` | Handler-level test |
| Platform MVC advice | Unsupported method/media type | 405 `METHOD_NOT_ALLOWED`; 415 `UNSUPPORTED_MEDIA_TYPE` | `mvcBindingAndContentFailuresHaveSpecificSafeStatuses` | Handler-level test |
| Platform MVC advice | Unexpected exception | 500, `INTERNAL_ERROR`, correlation ID and safe message | `unexpectedFailureReturnsNonDisclosingInternalErrorWithCorrelationId` | Handler-level test |
| Platform resource-server filter | Missing/invalid bearer or wrong audience | 401 | `PlatformControlPlaneHttpSecurityTest` asserts rejection | Filter-chain response body is not established by advice tests |

Important distinction: the WMS advice explicitly maps selected authentication exceptions to 401, while resource-server authentication failures are handled by Spring's `BearerTokenAuthenticationEntryPoint`. The same separation applies to Platform. Do not document one JSON envelope as guaranteed for all 401 responses. The inspected platform advice has no explicit 401 or 429 handler; platform filter-chain authentication remains a separate boundary.

#### Optimistic-version route coverage — evidence classification

Source-level `expectedVersion` requirements are present on selected tenant/master-data/role operations, and the replenishment task transition uses a conditional expected-status/version update. This does not establish uniform coverage across all mutations.

| Operation family | Source contract | HTTP / MySQL stale-write evidence status |
|---|---|---|
| Tenant profile update | Required non-negative `expectedVersion`; service compares loaded JPA version before save | `WmsTenantProfileControllerHttpTest` verifies DTO forwarding and invalid-value 400; `WmsTenantProfileMySqlIntegrationTest` verifies sequential stale-version conflict and no extra audit row. A stale-version HTTP 409 assertion and concurrent MySQL two-writer race remain unverified |
| Warehouse update/status | Required version; service compares and uses tenant/resource/version-qualified update | Controller test inventory proves selected transport cases; a dedicated stale-version HTTP assertion and concurrent stale-write result were not identified in the focused evidence reviewed here |
| Item/category/lot versioned update/status | Service checks current version and conditional SQL update | Route-specific stale-version status/body and per-resource concurrent MySQL evidence remain to be mapped |
| Role update/deactivate/permission replacement | Tenant lock plus expected-version comparison; conditional writes for update/deactivate; permission replacement serialized under tenant lock | Full concurrent stale-version and conflict-response matrix remains to be mapped |
| Replenishment rule update | Service checks expected version before mutation | Route-specific stale-version HTTP assertion and concurrent MySQL test mapping remain open |
| Replenishment task transitions | Expected status/version included in conditional transition for the inspected confirmation path | Do not generalize the confirmation test to release/assign/start/cancel or other commands without inspecting each path |

The WMS advice maps `IllegalStateException` to 409, which is the source-level mapping used by several stale-version checks. That mapping alone does not prove a given stale request reaches the advice with no partial mutation or audit side effect. The next implementation-grade test slice should assert: stale request returns the documented 409 envelope; persisted business row/version is unchanged; no audit row or downstream inventory side effect is written; and a concurrent MySQL race yields at most one successful update.

### 2.13 Identity and tenant-profile HTTP contract — focused recheck (2026-12-02)

This pass re-opened the production controllers and their MockMvc tests rather than relying only on the earlier route summary.

#### Public authentication endpoints — six source mappings

Controller prefix: `/api/wms/v1/auth`. Registration requires the `wms` profile, servlet web application and `WmsPublicAuthEndpointsEnabledCondition` (WMS JWT enabled plus public auth endpoint switch enabled). Request DTOs use Jakarta validation before service invocation.

| Method + path | Request validation | Success contract | HTTP evidence in `WmsAuthenticationControllerHttpTest` |
|---|---|---|---|
| `POST /credentials` | `email`: nonblank, email format, max 254; `password`: nonblank, max 128 | 200; `{tenantSelectionToken,memberships[]}` | Verified: response fields and socket peer / forwarded header passed to throttle-aware authentication service |
| `POST /tenant-selection` | token nonblank max 8192; membership public ID nonblank max 36 | 200; `{accessToken,tokenType:"Bearer"}` | Verified: valid token exchange; separate test verifies invalid JWT maps to 401 `AUTHENTICATION_FAILED` with generic message |
| `POST /password-reset-requests` | email nonblank, valid email, max 254 | 200; `{accepted:boolean}` | Verified: generic accepted response |
| `POST /password-resets` | action token nonblank max 512; new password nonblank max 128 | 204; empty body | No direct completion-route assertion found in this HTTP test |
| `POST /email-verification-requests` | email nonblank, valid email, max 254 | 200; `{accepted:boolean}` | No direct route assertion found in this HTTP test |
| `POST /email-verifications` | action token nonblank max 512 | 204; empty body | No direct completion-route assertion found in this HTTP test |

The current test class exercises seven HTTP cases across all six routes: credential login, tenant selection, password-reset request and completion, email-verification request and completion, plus invalid tenant-selection JWT handling. It verifies success status/body and exact delegation for both action-token completion routes. It does not prove invalid/expired/consumed action-token persistence behavior, transaction rollback, or token replay resistance; those require service/MySQL evidence. The tenant-selection controller additionally validates `token_use=tenant_selection`, nonblank subject and credential-version claim before issuing the access token; membership binding and token-purpose separation remain security-critical service/decoder contract details.

#### Authenticated password change — one source mapping

`POST /api/wms/v1/auth/password-changes` accepts `currentPassword` and `newPassword`, both nonblank and max 128 characters. It extracts `WmsAuthenticatedPrincipal.userPublicId`, delegates to `WmsPasswordManagementService.changePassword`, and explicitly returns 204 with no body. It is gated by `WmsHttpApiEnabledCondition`, not the public-auth switch.

`WmsPasswordChangeControllerHttpTest` proves the mapping remains registered when `wms.security.http.auth-endpoints-enabled=false`, and proves an anonymous request receives 401. It does not currently assert an authenticated successful change, validation failures, incorrect current password, password policy rejection, credential-version increment/token invalidation, or persistence rollback. The 204 status is source-confirmed, but successful HTTP execution is not yet test-confirmed.

#### Current tenant profile — two source mappings

Prefix: `/api/wms/v1/tenants/current/profile`; gated by the WMS JWT HTTP API condition. The controller obtains the tenant identity exclusively from the authenticated `WmsAuthenticatedPrincipal`; it does not accept a tenant selector in the path or request DTO.

| Method + path | Request / response | Success status | HTTP test evidence |
|---|---|---:|---|
| `GET /` | No request body; response fields: publicId, tenantCode, legalName, displayName, status, timezone, defaultCurrency, version | 200 | Verified authenticated current-tenant read; anonymous 401; tests verify tenant selectors in headers/query are ignored and internal IDs/secrets are not exposed |
| `PUT /` | legalName nonblank max 200; displayName nonblank max 150; timezone nonblank max 60; defaultCurrency nonblank exactly 3 chars; expectedVersion required and >= 0; returns same profile response shape | 200 | Verified request DTO forwarding including expectedVersion, selected fields and tenant-selector injection ignored; invalid currency returns 400 `INVALID_REQUEST` without service interaction; anonymous mutation returns 401 |

The HTTP test does not prove stale expectedVersion returns 409. However, the separate `WmsTenantProfileMySqlIntegrationTest.updatesOnlyCurrentTenantProfileAndWritesTransactionalAuditEvent` does exercise the real service against MySQL: it updates version 0→1, submits stale version 0, asserts `WmsTenantProfileConflictException`, and verifies the audit row count remains one. This is sequential stale-write evidence; it does not establish a concurrent two-writer race or the HTTP 409 envelope. Add those two assertions before treating the tenant-profile route's optimistic concurrency contract as fully verified.

#### Consolidated evidence boundary

- Authentication and profile HTTP tests are `@WebMvcTest` slices with mocked application services. They prove controller binding, response serialization, selected security behavior and service forwarding; they do not prove the underlying database transaction.
- No change to the runtime API is proposed by this audit. The immediate implementation-grade test candidates are the three uncovered public-auth routes, authenticated password-change success/failure, and tenant-profile stale-version HTTP + MySQL behavior.
- Keep the public anonymous authentication/action-token endpoints distinct from the authenticated password-change endpoint. Disabling public auth endpoints must not silently remove password change from an otherwise enabled JWT-protected API.

### 2.14 Optimistic-version test evidence — tenant profile versus warehouse (2026-12-02)

A focused recheck of the MySQL integration fixtures refines the earlier version-coverage classification:

- **Tenant profile:** `WmsTenantProfileMySqlIntegrationTest.updatesOnlyCurrentTenantProfileAndWritesTransactionalAuditEvent` uses the real WMS service and MySQL 8.4. It verifies the successful update increments version 0→1, a subsequent request with stale version 0 throws `WmsTenantProfileConflictException`, and the tenant audit-event count remains one. This is sequential stale-write/service evidence. It does not prove a simultaneous two-writer race or the HTTP 409 response body.
- **Warehouse/location:** `WmsWarehouseTenantIsolationMySqlIntegrationTest` proves tenant A/B list/detail isolation, page bounds and tenant-scoped page results, foreign-parent rejection, cross-warehouse parent rejection, and hierarchy-cycle rejection without changing the parent link. It passes expectedVersion 0 for location update calls, but those cases fail because the supplied parent reference is invalid or creates a cycle; they are not stale-version conflict tests. No warehouse update/status stale-version MySQL assertion was identified in this fixture.
- **Role management:** the reviewed `WmsRoleManagementServiceTest` evidence establishes permission/tenant mismatch denial and bounded pagination. It is not a MySQL concurrent stale-version test. The service's tenant-row lock and role version checks remain source-confirmed; transaction/race behavior requires a dedicated MySQL test.
- **Replenishment rules/tasks:** source confirms rule update/deactivate version checks and conditional task transitions. Existing MySQL planning/concurrency tests are strong evidence for task command concurrency and duplicate requests, but should not be counted as stale-version coverage for every rule/task mutation unless the assertion explicitly submits an outdated version and checks the persisted row/audit state.

Consequently, tenant-profile stale-version evidence is stronger than the earlier summary stated, while warehouse, role and replenishment route coverage remains incomplete. Keep these evidence categories separate: source guard, unit/service test, sequential MySQL stale request, concurrent MySQL race, and HTTP status/body test.

## 3. Initial gap register

| ID | Finding | Classification | Priority | Status | Next evidence |
|---|---|---|---|---|---|
| CAP010-F01 | Consolidated public method/path/request/response/permission matrix remains absent; source trace now covers all 21 controllers / 145 mappings but runtime registry and complete response/error matrix remain unverified | Documentation + verification gap | P1 | PARTIALLY CLOSED | Compare normalized source mappings with full-runtime RequestMappingHandlerMapping and complete success/error DTO/status per route |
| CAP010-F02 | Collection defaults/maxima are inventoried; inventory/item/warehouse count predicates and several stable orderings are source-checked, but fixed-cap truncation, schema uniqueness dependencies, deep-offset cost and high-cardinality behavior remain unverified | Verification/documentation gap | P1 | PARTIALLY CLOSED | Verify active-schema uniqueness constraints, all remaining route queries, EXPLAIN/high-cardinality behavior and client handling of capped arrays; inventory count currently uses Integer |
| CAP010-F03 | Scheduling `LocalDateTime` tenant timezone/DST semantics and platform UTC-expiry wire format are unresolved | Product/architecture decision | P0 for scheduling integration | OPEN | Record approved interpretation and trace persistence, API, workers and UI; preserve current v1 values pending decision |
| CAP010-F04 | Request ID behavior is traced for high-risk workflows and expectedVersion checks are source-confirmed for selected tenant/master-data/role/replenishment writes; full mutation coverage and concurrency proof remain incomplete | Verification/documentation gap | P1 | PARTIALLY CLOSED | Complete route-by-route version/requestId inventory; verify direct-JDBC version guards, conflict HTTP responses, concurrent MySQL stale-write tests and transaction rollback |
| CAP010-F05 | Current WMS/platform advice envelopes and selected tests are inventoried; filter-chain 401 bodies and route-specific exception/status paths remain unverified | Verification gap | P1 | PARTIALLY CLOSED | Exercise representative current HTTP validation/auth/not-found/conflict/unexpected paths through real route and security chains |
| CAP010-F06 | API compatibility/change policy is not attached to every contract entry | Governance gap | P2 | OPEN | Add versioning/change classification to endpoint register |

## 4. Audit protocol

For each current controller mapping, record:
1. HTTP method and complete path.
2. Path/query/body DTO fields, validation annotations and public identifiers.
3. Authenticated principal source, tenant/membership resolution and permission code.
4. Application service method and downstream service calls.
5. Response type/JSON shape and success status.
6. Error categories and safe public error code/message.
7. Collection default/max/page semantics and stable ordering.
8. Request ID/idempotency behavior, payload conflict and replay result.
9. Optimistic version requirements and conflict behavior.
10. Temporal field type, timezone authority, persistence and worker interpretation.
11. Existing test method and evidence class (unit, HTTP, MySQL, concurrency).
12. Missing evidence, compatibility impact and remediation decision.

## 5. Safety and compatibility boundaries

- Do not replace endpoint-specific response shapes with a universal envelope.
- Do not change existing success status codes as a cleanup-only task.
- Do not add unbounded generic request-size or pagination defaults without measured payload/query requirements.
- Do not reinterpret `LocalDateTime` as UTC or silently apply the server timezone.
- Do not generate a generic idempotency filter that changes command-specific semantics.
- Do not mark route coverage complete based on controller count or annotation count alone.
- Keep API documentation changes paired with source changes in the same PR.

## 6. Next sequence

1. Verify the effective Spring route registry for all 21 controllers / 145 source mapping annotations, including conditional activation, composed mappings and profile-specific behavior.
2. Deep-check paginated query count/filter equivalence, stable ordering under ties, tenant predicates, offset safety and the compatibility switch between legacy arrays and page objects.
3. Complete the temporal persistence/serialization trace for every event timestamp and date-only field; define the still-unresolved tenant-local schedule and DST contract without reinterpreting v1 values.
4. Finish request identity and optimistic-version matrix per mutation: unique key scope, command fingerprint, replay versus conflict, concurrency behavior and transaction rollback evidence.
5. Build route-specific HTTP success/error status and response-body matrix from current MockMvc tests and advice; identify endpoints with only service/MySQL evidence.
6. Reconcile findings with CAP-001–009 gap registers and continue CAP-011/CAP-012 discovery without treating audit evidence as implementation closure.

**CAP-010 remains IN PROGRESS.** This pass adds source-traced documentation only; no runtime behavior, schema, route, permission, or timestamp semantics were changed.

### 2.15 Post-audit authenticated HTTP boundary evidence — 2026-12-04

The 2026-12-02 source trace remains the method/path inventory baseline (21 controller files / 145 source mapping annotations). The following PRs add narrow HTTP evidence after that source checkpoint:

- **PR #532 (merged):** authenticated operational-summary permission denial maps `AccessDeniedException` to HTTP 403. The service is mocked in this HTTP test; persisted permission evaluation and tenant SQL remain supported by separate service/MySQL evidence.
- **PR #533 (merged):** authenticated HTTP principal and command forwarding plus 403 mapping for direct inventory posting and outbound allocation. This does not authorize `WMS_INVENTORY_POST` in tenant role templates and does not complete the C1 policy.
- **PR #530 (closed as superseded):** its four remaining C1 HTTP boundary cases were replayed onto current main by PR #536 and merged after Backend CI, OSV, CodeQL and authenticated DAST passed. The merged tests prove anonymous 401/no service invocation, authenticated principal/command forwarding, and application-layer denial to 403 for picking confirmation, putaway confirmation, shipping commit and inventory-adjustment posting. Because application services are mocked, these tests do not replace persisted permission, tenant SQL, SoD, rollback or fresh-MFA evidence.

These slices improve selected route-family coverage but do not complete the route-to-service-to-query-to-test matrix or CAP-002 tenant isolation verification. The source mapping count is not a runtime RequestMappingHandlerMapping dump.


### 2.16 Authentication HTTP contract revalidation — 2026-12-04

A fresh read of `WmsAuthenticationControllerHttpTest` on main after PR #536 confirms direct MockMvc coverage for all six `WmsAuthenticationController` mappings:

| Route | Current HTTP evidence |
|---|---|
| `POST /credentials` | 200 response; socket peer and forwarded-header values are delegated to credential authentication |
| `POST /tenant-selection` | Valid purpose-bound selection token returns a Bearer access token; invalid JWT returns generic 401 |
| `POST /password-reset-requests` | 200 generic accepted response |
| `POST /password-resets` | 204 and exact action token/new password forwarded |
| `POST /email-verification-requests` | 200 generic accepted response and exact email forwarded |
| `POST /email-verifications` | 204 and exact action token forwarded |

This closes the narrow **six-route HTTP-adapter coverage gap**; it does not close CAP-010's consolidated API contract, effective runtime mapping, endpoint-specific error matrix, or CAP-002 identity lifecycle requirements. Mocked service boundaries do not prove action-token persistence, expiry, one-time consumption, replay rejection, credential-version changes, or MySQL rollback. Keep those claims tied to the corresponding service and MySQL integration evidence.

The separate `WmsPasswordChangeControllerHttpTest` also verifies authenticated password-change request forwarding and 204, in addition to anonymous 401 and validation rejection. It remains distinct from the six public-auth routes above.
