# Inventory Master Data Route-to-Query Trace — 2026-11-29

**Status:** Focused source trace completed for the 21-mapping inventory master-data controller. This is not a whole-WMS tenant-isolation certification.
**Baseline:** `main` after PR #410 merged (inventory master-data MySQL A/B tests).
**Scope:** `WmsInventoryMasterDataController` → `WmsInventoryMasterDataService` → tenant-owned SQL predicates and parent/child lookups.

## 1. Principal and authorization boundary

- Every controller method obtains `WmsAuthenticatedPrincipal` from the Spring Security `Authentication`; the controller does not accept tenant, user, or membership identifiers in request DTOs.
- If the authentication principal is not a `WmsAuthenticatedPrincipal`, the controller fails rather than accepting a caller-supplied identity.
- Every application-service operation resolves current membership through `WmsMembershipAccessService` and checks a named permission before accessing the relevant tenant-owned records.
- Tenant identity used by SQL is the resolved `access.tenantId()`, not a request parameter or DTO field.
- Static `/items/lookup` is declared after the variable `/items/{itemPublicId}` mapping in source. Spring's specificity rules should select the static mapping, but the effective runtime mapping registry and HTTP routing behavior remain an explicit HTTP-test item.

## 2. Route-to-service trace

| Route | Service method | Permission | Tenant/query boundary reviewed |
|---|---|---|---|
| GET `/uoms` | `listUoms` | `WMS_UOM_CATALOG_READ` | Global read-only UOM catalogue; optional dimension is enum-allowlisted; result bounded to 200. |
| GET `/item-categories` | `listCategories` | `WMS_ITEM_CATEGORY_READ` | `item_categories.tenant_id = access.tenantId()`; parent join also requires `p.tenant_id = c.tenant_id`; bounded to 500. |
| POST `/item-categories` | `createCategory` | `WMS_ITEM_CATEGORY_MANAGE` | Tenant row lock; parent resolved by tenant + public ID before insert; tenant ID comes from membership access. |
| PUT `/item-categories/{id}` | `updateCategory` | `WMS_ITEM_CATEGORY_MANAGE` | Category lookup/update includes tenant ID; parent resolution tenant-scoped; cycle check runs within the tenant. |
| POST `/item-categories/{id}/status` | `changeCategoryStatus` | `WMS_ITEM_CATEGORY_MANAGE` | Category update and active-child/item counts are tenant-scoped. |
| GET `/items` | `listItems` / `listItemsPage` | `WMS_ITEM_READ` | Item rows filtered by tenant; category join constrained to same tenant; paged count uses tenant ID; page size capped at 100. |
| POST `/items` | `createItem` | `WMS_ITEM_CREATE` | Tenant lock; category lookup requires active category in same tenant; UOM catalogue lookup is global reference data. |
| GET `/items/{id}` | `getItem` | `WMS_ITEM_READ` | `requireItem(tenantId, publicId)` is the tenant-scoped lookup boundary. |
| PUT `/items/{id}` | `updateItem` | `WMS_ITEM_UPDATE` | Before-read and update both bind tenant ID + item public ID + expected version; category resolution is tenant-scoped. |
| POST `/items/{id}/status` | `changeItemStatus` | `WMS_ITEM_STATUS_MANAGE` | Item update and inventory-balance occupancy check bind tenant ID and item ID. |
| GET `/items/lookup` | `lookupItemByIdentifier` | `WMS_ITEM_READ` | Identifier lookup uses tenant ID; verify static route resolution at HTTP level. |
| GET `/items/{id}/identifiers` | `listIdentifiers` | `WMS_ITEM_READ` | First resolves tenant-owned item, then queries identifier by tenant ID + item ID. |
| POST `/items/{id}/identifiers` | `addIdentifier` | `WMS_ITEM_IDENTIFIER_MANAGE` | Tenant lock; item resolved within tenant; insert includes tenant ID + item ID. |
| PUT `/items/{id}/identifiers/{identifierId}` | `updateIdentifier` | `WMS_ITEM_IDENTIFIER_MANAGE` | Parent item and identifier lookup are both constrained by tenant + item; update must retain both predicates. |
| DELETE `/items/{id}/identifiers/{identifierId}` | `removeIdentifier` | `WMS_ITEM_IDENTIFIER_MANAGE` | Parent item and identifier lookup are both constrained by tenant + item; delete must retain both predicates. |
| GET `/items/{id}/uom-conversions` | `listUomConversions` | `WMS_ITEM_READ` | Resolves tenant-owned item before querying conversions by tenant + item. |
| POST `/items/{id}/uom-conversions` | `addUomConversion` | `WMS_ITEM_UOM_CONVERSION_MANAGE` | Tenant-owned item; UOM codes resolved against global active reference catalogue; conversion insert binds tenant + item. |
| POST `/items/{id}/uom-conversions/deactivate` | `deactivateUomConversion` | `WMS_ITEM_UOM_CONVERSION_MANAGE` | Resolves tenant-owned item; conversion lookup and update bind tenant + item + from/to codes. |
| GET `/items/{id}/lots` | `listLots` | `WMS_LOT_READ` | Resolves tenant-owned item before listing lots by tenant + item; optional status is validated. |
| POST `/items/{id}/lots` | `createLot` | `WMS_LOT_MANAGE` | Resolves tenant-owned item; insert binds tenant + item. |
| POST `/items/{id}/lots/{lotId}/status` | `changeLotStatus` | `WMS_LOT_MANAGE` | Resolves tenant-owned item and lot by tenant + item + lot public ID; versioned update. |

*The table enumerates all 21 declared controller mappings; list and detail behaviors are shown separately where one mapping selects paged vs unpaged service behavior. This is a source annotation inventory, not proof of the effective Spring runtime mapping registry.*

## 3. Evidence added by PR #410

PR #410 adds MySQL 8.4/Testcontainers A/B coverage for inventory master data after the production UOM audit subject length defect was fixed in #409. The test covers foreign category parents, category updates, item category references, item reads/updates, identifiers, lots, UOM conversions, lot status, and deactivation paths, including no-side-effect assertions for rejected cross-tenant operations.

This closes a previously missing MySQL A/B test slice; it does not prove every mapping, query, or concurrent race is covered.

## 4. HTTP evidence update (PR #463 — merged)

The focused MockMvc addition exercises authenticated `GET /items/lookup` and nested `GET /items/{itemPublicId}/lots`. It asserts static lookup route resolution, authenticated principal forwarding, and parent item public ID forwarding to the service. It does not cover the remaining 19 declared mappings or prove MySQL tenant A/B behavior. Backend CI (including full regression and runtime packaging), CodeQL and authenticated WMS API DAST passed after the cancelled CI job was rerun; the PR then merged. This is focused HTTP/security-chain evidence only.

## 5. Remaining verification gates

1. Add HTTP-level routing test proving `GET /items/lookup` resolves to lookup, not the public-ID detail route, and rejects missing/foreign tenant context.
2. Add explicit foreign-parent + foreign-child combinations for identifier, conversion, and lot operations at the HTTP boundary, not only direct service/adapter level.
3. Review complete method bodies for `updateIdentifier`, `removeIdentifier`, `addUomConversion`, `deactivateUomConversion`, `listLots`, `createLot`, and `changeLotStatus` against their exact SQL statements and transaction boundaries.
4. Add concurrent update tests for parent deactivation vs child/item creation where tenant locks are intended to serialize operations.
5. Verify pagination count and content use identical tenant and filter predicates whenever search filters are added.
6. Capture effective Spring request mappings from an integration context; source annotation counts are not a substitute for runtime mappings.

## 6. Evidence classification

- **Source reviewed:** controller principal forwarding, service permission gates, tenant predicates and selected parent/child joins described above.
- **MySQL integration verified:** the cases enumerated in PR #410.
- **Not yet certified:** all HTTP mappings, every SQL statement, concurrency interleavings, and future search/export filters.

Do not mark the inventory master-data route family fully certified until the remaining HTTP and concurrency gates are covered.
