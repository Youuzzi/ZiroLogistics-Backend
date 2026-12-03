# CAP-008 Reporting HTTP Boundary Remediation

**Status:** IN PROGRESS  
**Scope:** Authenticated HTTP boundary verification only  
**Related audit:** `docs/audits/backend-capability-audit.md`, section 5.14

## Finding and revalidation

The current `WmsOperationalReportingHttpBoundaryTest` already proves anonymous requests receive HTTP 401 without invoking the reporting service. It also contains an authenticated MockMvc success case that forwards the exact resolved `WmsAuthenticatedPrincipal` and verifies the response. The earlier audit wording that HTTP coverage was anonymous-only became stale after that success case was merged.

The remaining narrow gap is the HTTP mapping of a persisted permission denial to HTTP 403 for an authenticated WMS principal.

## Remediation

Add an authenticated MockMvc case that:

- Supplies a resolved `WmsAuthenticatedPrincipal` through Spring Security authentication.
- Stubs the application service to raise Spring Security's `AccessDeniedException`, representing a persisted permission denial from the service boundary.
- Verifies the endpoint returns HTTP 403 and that the authenticated principal reached the application service.

## Evidence boundary

This test proves the HTTP adapter maps an application authorization denial to 403. It does **not** replace MySQL tests for persisted tenant scoping and permission enforcement, nor does it prove report completeness, query performance, or a full JWT decoder/converter path. Product scope for additional report types, filters, pagination and exports remains a separate decision.

## Verification

Backend CI, CodeQL, OSV and authenticated DAST must pass before this remediation is considered verified.


## 2026-12-04 — MySQL A/B tenant isolation for all seven workflow aggregates

The service builds seven fixed-table status aggregates: inbound receipts, putaway tasks, outbound shipments, inter-warehouse transfers, replenishment tasks, stock counts, and inventory adjustments. Each query includes the resolved `tenant_id` predicate. Before this follow-up, the MySQL tenant-isolation integration test proved only the inventory-position aggregate; the other seven-table predicate checks were mock-level SQL-parameter assertions.

The follow-up integration test seeds two independent tenants with one row in each workflow table. Tenant A's rows use `DRAFT`; tenant B's rows use `CANCELLED`. It then executes the actual `operationalSummary` service against MySQL for both principals and asserts that each tenant sees exactly its own status in all seven aggregate result sets.

**Evidence boundary:** this is database-backed A/B evidence for the seven current status aggregates and the existing inventory-position query. It does not establish a broader reporting catalogue, date/filter semantics, pagination/export, high-cardinality query performance, or every possible future report query. Those remain CAP-008 scope and NFR work.

The integration test uses direct SQL only to seed minimal tenant-owned workflow documents. It does not change production reporting SQL or workflow behavior.
