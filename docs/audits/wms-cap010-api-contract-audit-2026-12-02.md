# CAP-010 — API Contract, Pagination and Temporal Semantics Audit

**Date:** 2026-12-02
**Status:** IN PROGRESS — documentation baseline reviewed; controller/DTO/query trace and runtime contract verification remain open.
**Scope:** WMS v1 HTTP method/path contracts, request/response DTOs, error mapping, collection bounds, idempotency/version semantics, and temporal interpretation.

## Executive result

The repository has an API-family reference and a historical HTTP-semantics audit, but neither is a complete, current, endpoint-by-endpoint contract. The API reference explicitly describes itself as compatibility-oriented and says the family list is not a complete method/path/schema listing. The historical HTTP audit is tied to an older baseline and requires revalidation against current controllers and tests.

This CAP is an audit, not an authorization to change v1 compatibility, introduce a universal response envelope, convert success codes, or reinterpret existing timestamps.

## 1. Evidence reviewed

- `docs/api/wms-api-v1-reference.md` — API prefix, endpoint families, authentication, compatibility, errors, pagination and scheduling limitations.
- `docs/api/http-api-semantics.md` — historical status/error/request-limit/idempotency semantics; its recorded baseline is historical and must be refreshed.
- `docs/audits/tenant-route-controller-inventory-2026-11-29.md` — prior source inventory of 20 controllers and 132 mapping annotations; explicitly not a runtime mapping dump or complete route-to-query verification.
- `docs/audits/backend-capability-audit.md` — initial capability register and identified API/pagination/temporal gaps.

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

This differs from the historical inventory (20 controllers / 132 annotations): current source has one additional controller and 13 additional method-mapping annotations. This is a source annotation count only. It is not a Spring runtime mapping dump, does not prove that conditional/profile-gated controllers are active in a given deployment, and does not yet normalize class-level prefixes, composed annotations, or full effective paths. The route-by-route contract matrix remains outstanding.

## 2. Confirmed documentation-level gaps

### API method/path/DTO contract
- The current API reference lists endpoint families, not every HTTP method, full path, path/query/body field, response shape, permission, or error.
- The route inventory records controller mappings and injected services but does not trace every route through application service to SQL and persistence.
- The v1 response shape is intentionally heterogeneous. A universal response wrapper or blanket 201 conversion would be a compatibility change and is out of scope for routine cleanup.

### Pagination and collection bounds
- The API reference records endpoint-specific behavior: inventory balance/ledger page-size bounds; opt-in pagination for warehouse/location and item master lists; selected transfer/role pagination; fixed limits on other workflow lists.
- A complete route-by-route inventory of defaults, maximums, ordering stability, filters, count behavior and response metadata is not yet established.
- No generic pagination contract should be imposed until each route's existing clients and query semantics are traced.

### Temporal semantics
- The API reference identifies inbound expected-at, outbound scheduled-at and transfer scheduled-at as `LocalDateTime` in inspected contracts.
- The API reference explicitly says tenant-local interpretation, DST gap/overlap policy and conversion/storage semantics are not finalized.
- Frontend clients must not silently treat these values as UTC instants. Any contract change requires an explicit compatibility decision and temporal migration/worker impact review.

### Errors and idempotency
- The historical HTTP semantics document records 400/401/403/404/409/500 conventions and command-specific request IDs, but its baseline is historical.
- Idempotency is command-specific; POST does not imply idempotency. Key scope, payload conflict, replay response, and retention must be recorded per command.
- Current error serialization and controller exception mapping must be revalidated on current `main`; do not infer route behavior from a global exception handler alone.

## 3. Initial gap register

| ID | Finding | Classification | Priority | Next evidence |
|---|---|---|---|---|
| CAP010-F01 | Complete method/path/request/response/permission matrix is absent from the current API reference | Documentation + verification gap | P1 | Recount current controller mappings and trace every mapping to DTO/service |
| CAP010-F02 | Collection defaults/maxima/order/filter/count behavior is inconsistent and not centrally inventoried | Verification/documentation gap | P1 | Extract exact bounds from current controllers/services/SQL and test boundaries |
| CAP010-F03 | Scheduling `LocalDateTime` tenant timezone and DST semantics are unresolved | Product/architecture decision | P0 for scheduling integration | Record approved interpretation and trace persistence, API, workers and UI |
| CAP010-F04 | Command idempotency and optimistic-version contracts are not consolidated per route | Verification/documentation gap | P1 | Map request IDs/version fields to unique constraints and MySQL replay/conflict tests |
| CAP010-F05 | Error response contract is based partly on historical audit evidence | Verification gap | P1 | Exercise representative current HTTP validation/auth/not-found/conflict/unexpected paths |
| CAP010-F06 | API compatibility/change policy is not attached to every contract entry | Governance gap | P2 | Add versioning/change classification to endpoint register |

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

1. Recount current WMS controller mappings on `main` and reconcile the historical 20-controller/132-mapping inventory.
2. Build the exact method/path/DTO/permission/response matrix, starting with authentication, inventory, and high-impact stock mutation commands.
3. Extract exact collection bounds and verify lower/upper boundary plus stable ordering.
4. Trace all `LocalDateTime` fields through DTO, persistence and worker code; raise an ADR for unresolved tenant-local/DST policy rather than guessing.
5. Map command request IDs and optimistic versions to unique constraints and MySQL replay/conflict tests.
6. Refresh the HTTP error semantics using current MockMvc tests and representative routes.

**CAP-010 remains IN PROGRESS.** This initial discovery records documentation-level gaps only; no runtime behavior, schema, route, permission, or timestamp semantics were changed.
