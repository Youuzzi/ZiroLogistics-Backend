# Tenant Isolation Route-to-Query Verification Plan

**Status:** Active verification plan; tenant isolation remains partially verified.
**Original plan baseline:** `2b72fb4b7870e8312b643a2b5fb71321eab0ab45`.
**Source checkpoint reviewed for this plan refresh:** `main` at `02f3f73523d960c1cf781d82b9873140d627241c` (2026-12-05). The source inventory records 21 controller files / 145 mapping annotations; these are source counts, not runtime certification. PR #532 adds reporting permission-denial HTTP evidence, PR #533 adds direct inventory-post/outbound-allocation HTTP evidence, PR #536 merges authenticated C1 HTTP boundary evidence for picking/putaway/shipping/adjustment, and PR #537 adds MySQL reporting A/B isolation evidence. PR #530 was closed without merge. See [CAP-010](wms-cap010-api-contract-audit-2026-12-02.md) and the [current reconciliation](backend-documentation-reconciliation-2026-12-05.md).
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

## 10. Latest merged evidence — replenishment, stock count and transfer (2026-11-30)

- **#458 — replenishment confirmation:** MySQL 8.4/Testcontainers test rejects Tenant B serial ID submitted for Tenant A replenishment confirmation. It verifies no Tenant A inventory ledger, confirmation, confirmation-serial link or audit row is added; task and serial locations remain unchanged; a valid Tenant A serial can subsequently complete the task.
- **#460 — stock-count observation:** MySQL 8.4/Testcontainers test rejects Tenant B serial ID submitted against Tenant A stock-count line. It verifies no stock-count result, serial link or audit row is added and then records Tenant A's own serial successfully.
- **#461 — transfer dispatch:** MySQL 8.4/Testcontainers test rejects Tenant B allocation ID in Tenant A dispatch. It verifies Tenant A transfer remains RELEASED, on-hand and ledger are unchanged, Tenant B transfer remains DRAFT, and Tenant A's own allocation dispatch succeeds.

These tests establish only the named service-operation boundaries. They are not HTTP-boundary evidence and do not certify every route, bulk combination, race, or transfer/replenishment/stock-count mutation.

## 11. Existing shipment-allocation MySQL evidence and remaining focus

Existing shipment allocation evidence in `WmsOutboundShipmentMySqlIntegrationTest` includes `outboundAllocationRejectsForeignTenantNestedShipmentLineWithoutReservingStock` and `outboundAllocationRejectsMixedTenantBulkSerialIdsAtomically`. These are MySQL integration tests for a foreign shipment-line parent/child ID and a mixed-tenant serial collection, respectively; they do not certify every allocation reference or transition.\n\n1. Identity/invitation HTTP boundary, including inactive membership/tenant/user changes and selector binding.
2. Effective Spring mapping registry and real HTTP/security-chain/principal-forwarding coverage for high-risk tenant routes.
3. Other shipment allocation references and untested shipment state transitions beyond the existing foreign nested-line and mixed-tenant bulk-serial cases.
4. Remaining parent-child/bulk IDs for packing, stock count, transfer and replenishment beyond the exact cases now covered.
5. Inventory master-data 21 mapping HTTP/query/concurrency matrix; the existing source trace is a source-review artifact and not complete runtime verification.
6. MySQL A/B tests for all seven reporting workflows; current #456 evidence is SQL-construction/service-query level.
7. Async worker and command-runner tenant identity and failure behavior.

Do not mark P0.2 complete until the full route-to-query, runtime HTTP, nested/bulk, worker and evidence exit criteria are met.

## 12. Identity and inventory HTTP evidence — 2026-11-30

- **#464 — invitation acceptance HTTP boundary:** MockMvc exercises public new-user acceptance through the configured WMS security chain, existing-account acceptance with an authenticated principal, and blank-token HTTP validation. The existing-account service receives the authenticated user's public ID rather than a caller-supplied identity. This is HTTP/security-chain evidence with a mocked application service; token purpose and persistence semantics remain covered by separate MySQL tests.
- **#465 — inactive identity lifecycle:** MySQL 8.4/Testcontainers tests reject existing-account acceptance when the target tenant membership is SUSPENDED or REMOVED, and reject acceptance by a SUSPENDED global user. Rejected invitation tokens remain unconsumed and membership state is unchanged / not created. This supplements existing suspended-tenant and token-purpose tests.
- **#463 — inventory HTTP routing (merged):** Authenticated MockMvc checks cover static `/items/lookup` route resolution and nested item-lot forwarding of the authenticated principal and parent item public ID. Backend CI, CodeQL and authenticated DAST passed before merge. This remains focused HTTP/security-chain evidence; it does not certify the other inventory mappings or MySQL A/B behavior.

These additions do not certify all identity lifecycle state transitions, all 21 inventory mappings, or the full runtime Spring mapping registry.


## 13. Merged inventory HTTP routing evidence — 2026-11-30

- **#463 — inventory master-data HTTP boundary:** Backend CI (full regression, WMS packaging and Docker image), CodeQL and authenticated WMS API DAST all completed successfully. The PR was merged after the rerun of the previously cancelled Backend CI job.
- The MockMvc tests prove the static `GET /items/lookup` route is selected instead of the item-detail route, and that authenticated principal plus parent item public ID are forwarded to the lookup/lot service methods.
- Evidence classification: **HTTP boundary verified** for these two route paths only. Application services are mocked in this focused test; it is not MySQL A/B evidence and does not certify all 21 inventory master-data mappings.
- P0.2 remains IN PROGRESS. Remaining work includes the effective Spring mapping registry, other inventory mappings and nested/bulk parent-child cases, seven-workflow reporting MySQL A/B coverage, and async worker/command-runner tenant identity.


## 14. Stock-count same-tenant parent/child substitution — 2026-11-30

A new MySQL 8.4/Testcontainers scenario is being added for a case that is distinct from foreign-tenant ID rejection: tenant A owns two active stock counts on separate locations, and a line belonging to count B is submitted together with count A's parent public ID. The service must reject the mismatched parent-child pair and persist no count result or audit event. This verifies that tenant equality alone is not sufficient; the child must also belong to the exact parent supplied by the command.

Do not count this evidence until the test PR passes Backend CI, CodeQL, dependency scanning and authenticated DAST and is merged. P0.2 remains IN PROGRESS; other bulk and parent-child references remain open.


## 15. Outbound same-tenant shipment/line substitution — 2026-11-30

A focused MySQL 8.4/Testcontainers test is also being added for two outbound shipments owned by the same tenant. A line belonging to shipment B is submitted to the allocation command for shipment A. The service must reject the parent/child mismatch before reservation, allocation-row creation, shipment transition, or audit mutation.

This complements (but does not replace) the existing foreign-tenant nested-line and mixed-tenant serial-allocation tests. Do not count this as completed evidence until its PR passes required checks and merges. P0.2 remains IN PROGRESS.


## 16. Reporting and runtime route evidence merged — 2026-11-30

- **#467 — seven-workflow reporting A/B:** MySQL 8.4/Testcontainers test seeds tenant-specific statuses for inbound receipts, putaway tasks, outbound shipments, transfers, replenishment, stock counts and inventory adjustments. Each tenant's operational summary must return only its own status/count for all seven keys. This is query-result A/B evidence for the seven status aggregates, not a certification of every report filter.
- **#469 — effective Spring MVC registry:** runtime test asserts all 21 inventory master-data mappings are registered and confirms the static item lookup mapping is present. This verifies route registration, not every route's service/query tenant predicate.
- **#470 — stock-count same-tenant parent/child substitution:** pending MySQL CI; count B's line is submitted under count A's parent and must be rejected without result/audit writes.
- **#472 — outbound same-tenant parent/child substitution:** pending MySQL CI; shipment B's line is submitted under shipment A's parent and must be rejected before reservation/allocation/audit writes.


## 17. Transfer same-tenant allocation substitution — 2026-11-30

- **#474 — transfer allocation parent scope (merged):** MySQL 8.4/Testcontainers test submits an allocation belonging to transfer B to transfer A's dispatch command. The service rejects the mismatched parent/child pair without changing transfer state, inventory balances, or ledger rows; the valid allocation for transfer A then dispatches successfully.
- This supplements the existing foreign-tenant allocation dispatch test. It is service-level MySQL evidence for this exact dispatch operation, not HTTP-boundary or route-wide certification.

## 18. Replenishment and adjustment allocation parent integrity — 2026-11-30

- **#475 — replenishment task-line parent scope (merged):** MySQL 8.4/Testcontainers test creates two replenishment tasks in the same tenant. A line number that exists only under task B is submitted for confirmation under task A. The operation is rejected; no confirmation, ledger, audit, stock-balance or task-state side effects are permitted. This demonstrates exact task-parent scoping for the line-number command contract; it does not claim the API accepts a child public ID.
- **#476 — inventory-adjustment allocation relationship (merged):** MySQL 8.4/Testcontainers test attempts to reparent an allocation from adjustment A to a line belonging to adjustment B within the same tenant. The composite foreign key rejects the update; the original relationship, DRAFT document states, on-hand quantity, ledger and audit remain unchanged. This is database referential-integrity evidence, not a substitute for service/API route tests.
- Both PRs passed Backend CI, CodeQL Security Analysis, and authenticated WMS API DAST before merge. P0.2 remains IN PROGRESS: these results close only the named parent/child and referential-integrity cases.
