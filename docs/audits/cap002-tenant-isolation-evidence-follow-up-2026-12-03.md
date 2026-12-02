# CAP-002 follow-up: tenant-isolation evidence map

Date: 2026-12-03

## Purpose and status

This is a source/test evidence reconciliation for CAP-002. It is not a new security implementation, a complete CAP-002 audit, or a completion certification. The evidence below is present on the inspected `main` baseline. It must remain distinct from open PR evidence.

## Verified test evidence found on main

| Area | Existing test evidence | What it establishes | Boundary |
|---|---|---|---|
| Tenant profile | `WmsTenantProfileMySqlIntegrationTest` | Persisted permission is checked; forged cross-tenant principal and invalid profile values are rejected | Service/MySQL integration, not full JWT filter-to-DB path |
| Tenant profile HTTP | `WmsTenantProfileControllerHttpTest` | Current principal is passed to service; client tenant selectors in headers/query/body are ignored; response omits internal identifiers | MockMvc controller slice with mocked service |
| Role administration | `WmsRoleManagementServiceTest` | Re-resolves effective permissions, denies missing dedicated permissions before mutation, rejects cross-tenant role access and unauthorized delegation | Service unit tests with mocked persistence |
| Inventory master data | `WmsInventoryMasterDataTenantIsolationMySqlIntegrationTest` | Foreign tenant parents/nested identifiers rejected; page content/count scoped; foreign item identifiers and nested collections not disclosed | MySQL integration; not authenticated HTTP tenant A/B |
| Inventory posting | `WmsInventoryPostingMySqlIntegrationTest` | Read APIs tenant-scoped and bounded; duplicate posting and concurrent stock issue invariants | MySQL integration; no broad route authorization matrix |
| Receiving | `WmsInboundReceivingMySqlIntegrationTest` | Foreign receipt read not found; foreign warehouse/supplier/location/item references rejected; failed attempts preserve receipt, line and audit counts; foreign tenant cannot mutate owned receipt | MySQL integration and service-level identity |
| Warehouse/location | `WmsWarehouseTenantIsolationMySqlIntegrationTest` | Warehouse/location list/detail tenant-scoped; foreign location parent rejected; pagination bounded; cross-warehouse parent and hierarchy cycles rejected | MySQL integration; not full authenticated HTTP |
| Outbound/picking/packing/transfer | `WmsOutboundShipmentMySqlIntegrationTest` | Cross-tenant resources and nested references rejected; tenant A/B read/create isolation; foreign allocation/serial/membership references rejected; rollback and duplicate/concurrency cases covered | MySQL integration for selected workflow paths, not every command or HTTP route |
| Operational reporting | `WmsOperationalReportingMySqlTenantIsolationTest` | Reporting query tenant isolation | MySQL integration; only current reporting surface |

## Important distinctions

- These tests establish meaningful tenant-scoped persistence and service behavior for selected workflows. They do not prove every controller route uses the correct authenticated principal or that every SQL statement is tenant-scoped.
- MockMvc controller tests with mocked services establish request-to-service delegation and selector rejection, not database isolation.
- Unit tests with mocked JDBC establish guard ordering and no-interaction behavior, not SQL predicate correctness.
- MySQL Testcontainers tests establish database-backed behavior for the specific exercised operations, fixtures and assertions only.
- A passing test suite on an open PR is not evidence that its changes are on `main`.

## Remaining CAP-002 verification work

1. Build a route-to-service matrix for all tenant-facing controllers and classify each route by principal source, permission check, tenant predicate, mutation/audit behavior and correct-layer test.
2. Identify tenant-facing routes that have only anonymous-401 tests or mocked-service controller tests, and add authenticated positive/negative HTTP coverage where it closes a real boundary gap.
3. Review SQL paths not exercised by the existing MySQL tenant-isolation tests, especially nested child lookups and bulk operations. Require explicit tenant predicates on both parent and child joins where applicable.
4. Verify membership lifecycle and permission revocation behavior end-to-end from persisted membership state through JWT conversion to request denial; existing service tests alone do not establish the full filter-to-database path.
5. Keep Platform principal isolation separate from WMS tenant isolation; do not infer that one plane's test matrix proves the other.

## Non-claims

This follow-up does not mark CAP-002 VERIFIED or COMPLETE, does not claim all tenant-facing routes were enumerated, and does not authorize changes to role policy, membership grants, bootstrap state or production security configuration.
