# Stage 16 — API Contract and Operations Source Audit (2026-11-30)

**Source checkpoint:** `main` at `3491613f5d8f0596ee6b435359bd5d9ae259bbb5` (after #445, #446 and #448 merged).
**Status:** Source-reviewed; P1.1–P1.5 remain partial/in progress. This is not a production-readiness certification.
**Scope:** WMS and platform HTTP response/error contracts, collection limits/pagination, API description/OpenAPI, scheduled workers and temporal behavior.

## Executive findings

| Area | Current evidence | Disposition |
|---|---|---|
| Success response shape | Legacy v1 bare arrays, selected page objects and endpoint-specific DTOs | No universal envelope; preserve compatibility |
| Error response shape | WMS advice returns `code/message`; platform advice returns `code/message/correlationId` | Two different contracts |
| WMS error mapping | Broad WMS advice maps auth, validation, not-found, conflict and unexpected failures to safe generic response | Foundation exists; route-wide runtime matrix incomplete |
| Platform error mapping | #446 adds generic non-disclosing fallback with correlation ID and explicit MVC 400/405/415 mappings | Foundation strengthened; full HTTP route matrix remains open |
| Pagination | Opt-in page behavior exists for selected routes; many collections remain fixed-bound or bare-array | Partial; endpoint-specific contracts |
| OpenAPI | No springdoc/Swagger dependency or generated full API spec found; a narrow authenticated DAST YAML exists | P1.4 remains open |
| Scheduled work | Source search found one production `@Scheduled` worker: property-gated email outbox delivery | No warehouse-command scheduler found in this scan |
| Temporal contract | UTC storage/session conventions and bounded email retry/lease behavior exist; tenant-local scheduling/DST contract remains open | Partial |

## 1. P1.1/P1.3 — Response and error contracts

### Verified source evidence

- `WmsAuthenticationExceptionHandler` is a WMS-profile servlet `@RestControllerAdvice` with highest precedence. It maps authentication, access denied, not-found, invalid request, conflict, unsupported media type and unexpected exceptions to a safe `ApiError(code, message)`.
- `WmsApiErrorContractTest` uses standalone MockMvc to cover representative bad request, not-found, conflict, forbidden, malformed JSON, integrity conflict and unexpected-error responses. It asserts internal JDBC/stack details are not returned.
- `PlatformControlPlaneExceptionHandler` is scoped to `PlatformControlPlaneController` and returns `ApiError(code, message, correlationId)`.
- #446 adds a generic `Exception` fallback returning HTTP 500 with stable `INTERNAL_ERROR`, a generic non-disclosing message and correlation ID. It also explicitly maps constraint violations and MVC type mismatch to 400, unsupported media type to 415, and unsupported method to 405.
- #446 unit tests assert unexpected exception details are redacted, a correlation ID is present, and the MVC error statuses/codes are explicit. Backend CI, CodeQL and authenticated DAST passed before merge.
- Success responses are not a single global envelope. WMS v1 includes bare collection arrays, page objects for inventory balances/ledger, and endpoint-specific DTOs. The platform API has its own bounded projection/command response behavior.

### Risks and next steps

1. Do not introduce a breaking universal envelope in v1. Record response shape per endpoint and preserve established clients.
2. Expand full Spring Boot HTTP tests for platform malformed input, access denial, persistence failure, not-found, conflict and unexpected runtime exception. Verify safe body and correlation behavior at the HTTP boundary, not only direct handler invocation.
3. Add representative WMS HTTP tests across workflow controller families, not only standalone advice tests.
4. Define a versioned success/error contract before normalizing response shapes.

## 2. P1.2 — Pagination and collection limits

The existing [2026-11-28 collection pagination audit](wms-v1-collection-pagination-audit-2026-11-28.md) remains a useful inventory, but it predates #395 and #401. The current Stage 16 tracker records those two opt-in pagination changes.

Current behavior remains intentionally mixed:
- Warehouse/location and item master-data listing gained opt-in bounded pagination while legacy requests retain existing response compatibility.
- Inventory balance/ledger expose page objects with content and totals.
- Roles and stock transfers accept page/size but return bare arrays without a total count.
- Many operational collections remain fixed-limit lists (commonly 200; some master-data collections 500), so a returned array can be truncated without continuation metadata.
- Nested warehouse locations and item lots have their own collection bounds.

**Required next step:** refresh the endpoint-by-endpoint source matrix from current controller/service methods; do not roll out pagination by shared helper without checking stable ordering, count/data predicate equivalence, tenant scoping, safe offsets and v1 response compatibility.

## 3. P1.4 — OpenAPI/API description

- The main Maven descriptor contains no springdoc/Swagger dependency.
- No generated full WMS OpenAPI contract was found in the repository.
- `docs/security/wms-dast-authenticated-openapi.yaml` is a deliberately narrow authenticated DAST input covering a small subset of routes; it is not the product's complete API contract and must not be described as one.
- A curated Markdown API reference and historical HTTP contract matrix exist, but neither replaces an exhaustive machine-readable endpoint/schema/security description.

**Required next step:** stabilize endpoint response/error conventions first, then produce a curated, versioned OpenAPI document. Include authentication schemes, permission/security requirements, request/response schemas, error variants, pagination behavior and tenant context semantics. Keep the DAST specification separate from the consumer-facing contract.

## 4. P1.5 — Timezone and scheduled operations

### Scheduled-worker scan

A source search for `@Scheduled`, `@Async`, `@EventListener` and executor submissions found one production scheduled worker in the WMS package:

- `WmsEmailOutboxDeliveryWorker` is gated by `wms.identity.email.delivery.enabled=true` and polls at a configurable fixed delay (default five seconds).
- It uses an injected UTC clock, recovers stale PROCESSING leases, bounds stale recovery to at most 100 rows per poll, and claims one message per iteration.
- Existing temporal audit evidence records MySQL `FOR UPDATE SKIP LOCKED` claims, attempt-count fencing for sent/retry updates, stale lease recovery, bounded retry delays and dead-letter behavior.
- It is an identity email-delivery worker, not a tenant warehouse-command scheduler or tenant-local business schedule.

This is a bounded source scan, not a proof that no external scheduler, deployment-level cron, or future async path exists.

### Remaining temporal work

- UTC database session/persistence conventions are implemented and tested in selected paths.
- Tenant-local replenishment date handling has landed.
- A general tenant-local schedule contract is still missing: timezone ownership, DST nonexistent/repeated local times, recurrence persistence, serialization, misfire behavior, schedule edits, and worker execution semantics.
- Do not add tenant-local scheduled workflows until this contract and concurrency/lease semantics are reviewed.

## 5. Recommended execution order

1. Expand platform HTTP error-path coverage around the #446 fallback and correlation behavior.
2. Refresh the current collection endpoint matrix and identify high-volume fixed-limit routes.
3. Freeze response/error contract versioning decisions without changing v1 compatibility.
4. Generate a curated OpenAPI v1 contract after the previous decisions stabilize.
5. Define tenant-local schedule/DST contract before introducing scheduled WMS business operations.

## 6. Evidence and boundaries

- Source reviewed at mainline checkpoint `3491613`.
- #446 changes only platform controller error mapping and its tests; it does not alter platform permissions, authentication, tenant WMS error semantics, endpoint success shapes or database behavior.
- The DAST YAML is not represented as the full OpenAPI contract.
- P1.1–P1.5 remain open/partial; no API maturity work package is marked complete.
