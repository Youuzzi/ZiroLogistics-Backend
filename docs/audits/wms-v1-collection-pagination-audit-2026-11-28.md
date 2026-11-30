# WMS v1 Collection Bounds and Pagination Audit

> **Historical snapshot (2026-11-28).** Subsequent merged changes #395 and #401 add opt-in bounded pagination for warehouse/location collections and item master listing. The table below preserves the pre-change audit findings; current endpoint guidance is in the [WMS API v1 Reference](../api/wms-api-v1-reference.md) and [Stage 16 master tracker](../roadmap/stage16-master-roadmap-tracker.md).

**Audit date:** 2026-11-28
**Scope:** Source inspection of WMS HTTP collection routes and their application-service SQL. This is an implementation inventory, not a proposal to break the v1 response contract.

## Findings

WMS v1 currently has three different collection behaviors:

1. **Fixed bounded lists** return a bare JSON array and stop at a hard SQL limit. They do not expose whether additional rows were omitted.
2. **Offset-paginated lists** accept `page` and `size`, but several return only a bare array rather than a page envelope.
3. **Inventory balance/ledger** return a page object with `content`, `page`, `size`, `totalElements`, and `totalPages`.

This is not inherently a defect: existing v1 compatibility must be preserved. It is, however, a frontend integration constraint. A client must not assume a common page shape or that a bounded list contains every record.

## Verified endpoint inventory

| Endpoint | Current behavior | Limit / default | Response shape |
|---|---|---:|---|
| `GET /tenants/current/warehouses` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/uoms` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/item-categories` | Fixed bound | 500 | Bare array |
| `GET /tenants/current/items` | Fixed bound | 500 | Bare array |
| `GET /tenants/current/inbound-receipts` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/outbound-shipments` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/putaway-tasks` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/picking-tasks` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/packing-sessions` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/shipping` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/stock-counts` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/inventory-adjustments` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/replenishment-rules` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/replenishment-tasks` | Fixed bound | 200 | Bare array |
| `GET /tenants/current/stock-transfers` | Offset pagination | page=0, size=200; max size 200 | Bare array |
| `GET /tenants/current/roles` | Offset pagination | page=0, size=200; max size 200 | Bare array |
| `GET /tenants/current/memberships/{id}/roles` | Offset pagination | page=0, size=200; max size 200 | Bare array |
| `GET /tenants/current/inventory/balances` | Offset pagination + count | page=0, size=50; max size 200 | Page object |
| `GET /tenants/current/inventory/ledger` | Offset pagination + count | page=0, size=50; max size 200 | Page object |

The item master-data service also applies fixed caps to lot listings (500); the UOM and category endpoints are independently bounded. Warehouse detail queries apply a 500-row bound to nested locations. These nested collections need to be considered separately when the UI requires deep browsing.

## Implementation evidence

- Fixed 200-row reads are present in warehouse, inbound receiving, outbound shipment, putaway, picking, packing, shipping, stock count, adjustment, replenishment planning and task services.
- Item master-data uses 200 for UOMs and 500 for categories, items and lot collections.
- Inventory balance and ledger services validate non-negative page, size 1–200, and safe offset; both calculate a total count and return a page object.
- Role management and transfer services validate page/size (1–200) and safe offset, but return a bare list and do not calculate total count.
- Fixed-limit collection queries use deterministic orderings in the inspected list methods; this does not remove the truncation ambiguity.

## Frontend integration rules for the current v1 contract

1. Do not wrap bare arrays in a universal `data/meta` envelope in the backend without a versioned compatibility decision.
2. Do not assume a bare array with 200/500 rows is the complete dataset.
3. Build endpoint-specific API adapters; represent fixed-bound responses as potentially truncated until the endpoint provides explicit continuation metadata.
4. Use the page envelope only for inventory balances/ledger. For roles and transfers, page/size controls the SQL slice but the response has no total count.
5. Keep request sizes within the documented endpoint maximum. Do not send page values that overflow the safe offset.
6. Preserve tenant scoping and stable ordering when adding pagination; the tenant predicate must remain in both count and data queries.

## Recommended P1 follow-up

Before frontend integration, select a versioned pagination contract for operational collections. Prefer an additive v1-compatible transition where existing callers retain their current response shape and new clients opt into a documented page contract, or introduce a new API version if a universal envelope is required.

For large/fast-growing collections (inventory ledger, outbound/inbound documents, stock movements), evaluate keyset/cursor pagination rather than unbounded offset scans. Keep a stable compound cursor (timestamp + internal tie-breaker) and tenant-scoped count/filters. Avoid implementing one generic paginator before endpoint-specific sort, filter, and compatibility semantics are reviewed.

## Explicit non-claims

- This audit does not certify every nested collection or every query in every application service.
- A SQL limit is a resource bound, not proof that the UI can retrieve all records.
- No controller, DTO, response status, or database schema is changed by this audit.
