# Tenant Isolation Route-to-Query Verification Plan

**Status:** Active verification plan; tenant isolation remains partially verified.
**Original plan baseline:** `2b72fb4b7870e8312b643a2b5fb71321eab0ab45`.
**Current source checkpoint reconciled:** `main` source checkpoint `3491613f5d8f0596ee6b435359bd5d9ae259bbb5` (after #445, #446 and #448; later #443/#449 changes are documentation-only).
**Related baseline:** `docs/security/tenant-isolation-and-authorization.md`.

## 1. Existing positive evidence

- `WmsMembershipAccessService` resolves the authenticated user and selected membership together through persisted access rows.
- The access repository constrains user, membership, tenant, active membership state, tenant role ownership, and permission joins.
- Tenant-scoped services are expected to compare resolved principal identity and use the resolved internal tenant ID in SQL.
- Existing MySQL/Testcontainers and focused boundary tests cover selected identity, warehouse, inbound, outbound, inventory, putaway, picking, packing, shipping, transfer, stock count, adjustment, replenishment, reporting, and role-management paths. The merged #448 MySQL 8.4 mixed-tenant picking serial regression verifies rejection before picking confirmation, ledger, audit, reservation, or on-hand side effects. #445 separately verifies tenant-B barcode lookup and nested item-lot/UOM-conversion reads are not discoverable by tenant A.
- The existing security audit explicitly remains **PARTIALLY VERIFIED**, not a universal certification.

## 2. Verification method

Build a route-to-query traceability matrix. For every controller mapping, record:
1. HTTP method and route;
2. request identifiers and collection filters;
3. authenticated principal and membership resolution;
4. operation-specific permission;
5. application service entry point;
6. every SQL statement/repository method reached;
7. tenant-owned tables and parent/child relationships touched;
8. negative cross-tenant test evidence.

Trace detail, list, search, count, export, create, update, delete, confirm, post, release, and cancel operations independently. A secure read path does not prove the corresponding mutation path is secure.

## 3. High-risk cases to test

- Parent ID from tenant A combined with child ID from tenant B.
- Bulk request containing mixed-tenant public IDs.
- Nested references such as warehouse/location, item/lot/serial, inventory, shipment/order, transfer, adjustment, and replenishment task.
- Search, pagination, count, and report filters where a tenant predicate can be omitted.
- State transitions and posting operations after a resource was loaded.
- Duplicate/idempotency keys reused across tenants.
- Inactive tenant, membership, role, or user state changes between authentication and operation.
- Background workers and command runners that do not receive an HTTP tenant principal.
- Platform lifecycle commands and audit actor attribution.

## 4. Latest focused evidence — mixed-tenant picking serial confirmation (2026-11-30)

A new MySQL 8.4 integration scenario exercises a picking confirmation that combines one serial allocated to tenant A with a serial owned by tenant B. The service must reject the mixed serial list. The test snapshots and rechecks picking confirmation count, inventory ledger count, tenant audit count, allocated picking serial count, picking task status, shipment status, reserved quantity, and on-hand quantity. This is **MySQL integration evidence for this specific confirmation path only**; it does not close other picking routes, bulk identifier paths, or tenant isolation as a whole.

## 5. Latest merged focused evidence — inventory-master reads and picking confirmation (2026-11-30)

- **#445 — inventory master-data nested reads:** tenant A cannot discover tenant B's barcode identifier or list tenant B item's lots/UOM conversions. The test verifies the foreign-tenant rows remain present for tenant B and cross-tenant requests receive non-disclosing not-found behavior.
- **#448 — picking confirmation:** tenant A cannot confirm a picking request using a serial owned by tenant B. The MySQL test checks no confirmation, inventory ledger, audit, serial allocation, task/shipment state, reservation or on-hand side effects.

These are narrowly scoped MySQL 8.4/Testcontainers regressions. They do not prove every inventory master-data route, every picking command, every bulk/nested identifier, or route-wide tenant isolation.

## 6. Security boundary findings to preserve

- A selected membership public ID is a selector, not a credential.
- Tenant ID must originate from persisted membership resolution, never from an arbitrary request parameter or body.
- Cross-tenant identifiers should fail with non-disclosing not-found behavior where appropriate.
- A platform operator audit label is not an authenticated platform identity.
- Platform control-plane authority must not imply access to warehouse transaction data.

## 7. Evidence classification

Every result must be labelled as one of:
- **MySQL integration verified** — the actual MySQL query and schema were exercised.
- **HTTP boundary verified** — the route, authentication, and principal forwarding were exercised.
- **Service boundary verified** — selected service behavior or SQL predicates were checked, but not necessarily against MySQL.
- **Source reviewed** — code path inspected without runtime proof.
- **Not covered** — no adequate evidence yet.

Do not infer broad coverage from test class names or the total number of tests.

## 8. Exit criteria

1. Every WMS controller mapping is represented in the matrix.
2. Every tenant-owned query path has an explicit tenant/parent scope review.
3. High-risk nested and bulk references have negative MySQL integration tests.
4. Async, scheduled, and command execution identities are explicitly documented and tested.
5. Findings are tracked with severity, source evidence, test evidence, and remediation PR.
6. The final assurance statement remains conservative until all in-scope paths meet their evidence gate.


## 9. Remaining P0.2 focus after #445/#448

1. **Identity and invitation HTTP boundary:** test foreign/inactive membership selectors, token-purpose confusion and account/membership state changes through actual HTTP routes.
2. **Inventory master-data route completeness:** trace each of the 21 mapping annotations to service/repository predicates; separate list/search/detail/update/status and nested identifier/lot/UOM conversion paths.
3. **Bulk and parent-child combinations:** prioritize shipment allocations, stock-count lines/adjustments, packing packages/serials, transfers and replenishment task references; assert atomic rejection and no audit/ledger side effects.
4. **Reporting:** trace all seven workflow queries and every filter independently; the existing summary test is not a proof for every aggregate.
5. **HTTP coverage:** existing MySQL service-level regressions must not be labelled HTTP-boundary verified unless the real route, security chain and principal forwarding are exercised.

The next implementation PR should be selected only after the route-to-query matrix identifies a concrete uncovered high-risk path; do not add broad duplicate tests merely to increase test count.
