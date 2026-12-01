# CAP-008 Reporting HTTP Boundary Remediation

**Status:** IN PROGRESS  
**Scope:** Authenticated HTTP boundary verification only  
**Related audit:** `docs/audits/backend-capability-audit.md`, section 5.14

## Finding

The operational-summary HTTP boundary test previously proved anonymous requests receive HTTP 401 and that the reporting service is not invoked. It did not prove that an authenticated WMS principal reaches the controller and is forwarded unchanged to the application service.

## Remediation

Added an authenticated MockMvc case to `WmsOperationalReportingHttpBoundaryTest` that:

- Supplies a resolved `WmsAuthenticatedPrincipal` through Spring Security authentication.
- Exercises `GET /api/wms/v1/tenants/current/reports/operational-summary`.
- Verifies the controller returns the service response.
- Verifies the exact authenticated principal is passed to `WmsOperationalReportingService.operationalSummary`.

## Evidence boundary

This test proves HTTP route authentication/delegation and response serialization. It does **not** replace the existing MySQL service tests for persisted tenant scoping and permission denial, and it does not prove report completeness, query performance, or a full authenticated JWT decoder/converter path. Those remain separate verification and product-scope items.

## Verification

Backend CI, CodeQL, OSV and authenticated DAST must pass before this remediation is considered verified.
