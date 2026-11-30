# Inventory Master-Data Tenant Isolation Follow-up — 2026-11-30

**Source checkpoint:** `main` at `34d5f88cc9e4474ba1a5bb04e8519d4011a74172`.
**Scope:** Read-side information disclosure through barcode/identifier lookup and nested item collections.
**Status:** A focused MySQL 8.4 regression is proposed in PR #445; it is not merged evidence until CI passes and the PR merges.

## Source-reviewed paths

- `WmsInventoryMasterDataController` exposes `GET /items/lookup`, `GET /items/{itemPublicId}/lots`, and `GET /items/{itemPublicId}/uom-conversions`.
- `WmsInventoryMasterDataService.lookupItemByIdentifier` resolves the authenticated tenant and constrains `item_identifiers` by `x.tenant_id`; its item join also binds item tenant to identifier tenant.
- `listLots` and `listUomConversions` first resolve the item through the current tenant. A foreign item should therefore produce the same not-found behavior as an unknown item.
- Existing MySQL A/B coverage tests foreign item/category/identifier/lot mutation and item pagination. It did not separately exercise the foreign-tenant identifier lookup result or the foreign item nested lot/UOM-conversion list methods.

## Regression added in PR #445

The new MySQL 8.4/Testcontainers scenario creates an active item, barcode, lot and UOM conversion for tenant B, then attempts the three read paths as tenant A:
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
