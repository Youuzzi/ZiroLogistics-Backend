# Inventory Master-Data Tenant Isolation Follow-up — 2026-11-30

**Source checkpoint:** main after PRs #445 and subsequent 2026-11-30 tenant-isolation evidence merges.
**Scope:** Read-side information disclosure through barcode/identifier lookup and nested item collections.
**Status:** The focused MySQL 8.4 regression in PR #445 is merged evidence. Its scope remains limited to the three read paths below.

## Source-reviewed paths

- `WmsInventoryMasterDataController` exposes `GET /items/lookup`, `GET /items/{itemPublicId}/lots`, and `GET /items/{itemPublicId}/uom-conversions`.
- `WmsInventoryMasterDataService.lookupItemByIdentifier` resolves the authenticated tenant and constrains `item_identifiers` by `x.tenant_id`; its item join also binds item tenant to identifier tenant.
- `listLots` and `listUomConversions` first resolve the item through the current tenant. A foreign item should therefore produce the same not-found behavior as an unknown item.
- Existing MySQL A/B coverage tests foreign item/category/identifier/lot mutation and item pagination. It did not separately exercise the foreign-tenant identifier lookup result or the foreign item nested lot/UOM-conversion list methods.

## Regression added in PR #445

The merged MySQL 8.4/Testcontainers scenario creates an active item, barcode, lot and UOM conversion for tenant B, then attempts the three read paths as tenant A:
1. barcode lookup using tenant B's identifier value;
2. nested lot listing using tenant B's item public ID;
3. nested UOM-conversion listing using tenant B's item public ID.

All three must return `WmsResourceNotFoundException`. The test then confirms the tenant-B item, identifier and lot remain present. This provides evidence for these exact read paths only; it does not certify all 21 inventory-master-data mappings or every nested/bulk route.

## Remaining gaps

- HTTP-boundary tests for the same three routes with tenant A and B bearer identities.
- Search/filter/count equivalence for every inventory-master-data collection.
- Full per-mapping service-to-query trace, including category status, item status, lot status and identifier lifecycle transitions.
- Concurrency/duplicate identifier behavior and tenant ownership checks for every nested mutation.

Tenant isolation remains **PARTIALLY VERIFIED**.

## Reconciliation after PRs #458–#461

The following later merged MySQL 8.4/Testcontainers tests extend other tenant-owned workflow boundaries, but do not expand the scope of the inventory master-data 21-route trace:

- #458 rejects foreign-tenant serial IDs in replenishment confirmation without inventory-ledger, confirmation, confirmation-serial or audit side effects.
- #460 rejects foreign-tenant serial IDs in stock-count observation without result, serial-link or audit side effects.
- #461 rejects foreign-tenant transfer allocation IDs during dispatch without stock, ledger or transfer-state side effects.

The inventory master-data controller still has 21 declared mappings. The source trace in `inventory-master-data-route-query-trace-2026-11-29.md` documents the 21 route/service/permission/query boundaries, but runtime mapping-registry verification, complete HTTP route tests, and concurrency tests remain open. This follow-up remains **PARTIALLY VERIFIED**.
