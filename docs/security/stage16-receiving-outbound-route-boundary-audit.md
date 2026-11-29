# Stage 16 — Receiving / Outbound Route Boundary Audit (Evidence Snapshot)

**Reviewed against:** `main` at `2136645ff0f68cf869abb35ed9f71b7021e49362` (2026-11-29)
**Scope:** HTTP routes and service-level tenant boundary tests for receiving, outbound shipment, picking, and packing.
**Status:** source inventory only; this document does not mark tenant isolation complete.

## HTTP route inventory

| Area | Routes | Service access pattern |
|---|---|---|
| Inbound receipt | `GET /api/wms/v1/tenants/current/inbound-receipts`, `GET /{receiptPublicId}`, `POST`, `POST /{receiptPublicId}/lines`, `POST /{receiptPublicId}/post` | Principal-derived tenant; receipt, warehouse, supplier, supplier-address, location, item, lot, serial and line references resolved with tenant-scoped predicates. |
| Outbound shipment | `GET /api/wms/v1/tenants/current/outbound-shipments`, `GET /{shipmentPublicId}`, `POST`, `POST /{shipmentPublicId}/lines`, `POST /{shipmentPublicId}/lines/{linePublicId}/allocations`, `POST /{shipmentPublicId}/release` | Principal-derived tenant; nested shipment/line and warehouse/customer/item/location/serial references resolved within tenant. |
| Picking | `GET /api/wms/v1/tenants/current/picking-tasks`, `GET /{taskPublicId}`, `POST`, `POST /{taskPublicId}/assign`, `POST /{taskPublicId}/start`, `POST /{taskPublicId}/lines/{lineNumber}/confirm` | Principal-derived tenant; task, shipment, membership, line, staging location and serial inputs require scoped validation. |
| Packing | `GET /api/wms/v1/tenants/current/packing-sessions`, `GET /{sessionPublicId}`, `POST`, `POST /{sessionPublicId}/ready`, `POST /{sessionPublicId}/assign`, `POST /{sessionPublicId}/start`, `POST /{sessionPublicId}/packages`, `POST /{sessionPublicId}/packages/{packagePublicId}/lines`, `POST /{sessionPublicId}/packages/{packagePublicId}/seal`, `POST /{sessionPublicId}/complete` | Principal-derived tenant; session, package, picking-line, membership and serial inputs require scoped validation. |

## Existing test evidence

- Receiving MySQL integration tests cover cross-tenant receipt reads/references and a foreign line ID in posting, with rollback/no stock or audit side effects.
- Outbound MySQL integration tests cover cross-tenant shipment read/create references, foreign nested shipment line allocation, mixed-tenant serial allocation atomicity, tenant-isolated transfer read/create, and several nested location/package/serial boundaries.
- Picking/packing service tests include foreign task/session IDs returning not-found; outbound MySQL integration covers foreign package inside owned session and nested line/location references.
- HTTP authentication boundary tests assert authentication is required for inbound/outbound list, create, post and allocation routes.

## Still-needed verification (not claims of known vulnerabilities)

1. Add authenticated HTTP integration coverage for tenant A token attempting tenant B public IDs across every route above; verify generic not-found/denial and no side effects.
2. Explicitly exercise picking assignment with foreign membership IDs and packing assignment with foreign membership IDs.
3. Test bulk serial lists with mixed valid/foreign IDs for picking confirmation and packing package-line requests; assert atomic no-op on failure.
4. Test malformed/duplicate nested public IDs and path/body identity mismatches where applicable.
5. Review worker/async paths, native SQL, export/report/search/count endpoints and ensure tenant context is captured rather than inferred from user-supplied tenant IDs.
6. Keep test assertions on stock ledger, reservations, audit rows, idempotency records, workflow status and nested child rows—not only HTTP status.

## Completion criteria

Route inventory is complete only when each endpoint has a positive tenant-A case, negative tenant-B case, and side-effect assertion for mutating routes; cross-tenant references are validated at service boundaries and worker entry points; CI passes against the exact commit.