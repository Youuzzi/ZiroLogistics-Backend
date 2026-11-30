# Platform Control-Plane HTTP API Readiness

> **Historical snapshot (2026-11-28).** At this review checkpoint no production platform controller existed. That finding was superseded by merged PRs #420 and #434, which introduced governance command routes and bounded operator/tenant read APIs. Use the [WMS Central Platform Source Audit](wms-central-platform-source-audit-2026-11-30.md) and [Platform HTTP API v1 Contract](../security/platform-http-api-v1-contract.md) for current implementation status.

**Baseline:** `main` at `cd4026d7add5573c56faac89f9aa1059d9ba0e9c` (2026-11-28)
**Status:** Source inventory; no platform HTTP API is declared complete by this review.

## Existing foundation

- `PlatformSecurityConfiguration` defines an ordered, stateless security chain matching `/api/platform/v1/**`.
- The chain uses a dedicated platform JWT decoder and authentication converter and requires authentication for every matched request.
- Platform application services exist for tenant lifecycle and support-grant governance, with service-level permission evaluation and audit writes.
- Platform operator identity, JWT trust-domain separation, permission evaluation and controlled tenant bootstrap are separate from tenant Owner identity/bootstrap.

## Confirmed HTTP integration gap

The current production source tree contains platform security and application services, but no platform HTTP controller classes/mappings. A source search for platform `@RequestMapping` declarations returned no matching production endpoint. The security chain is therefore a protected boundary without the controller/API surface required by a frontend.

## API implementation prerequisites

Before exposing controllers:
1. Define endpoint inventory and stable v1 request/response DTOs.
2. Define operation-specific permissions and error semantics.
3. Bind the authenticated `PlatformAuthenticatedPrincipal`; never accept operator identity from request bodies.
4. Preserve service-layer permission checks; HTTP authorization is not a substitute.
5. Define idempotency and operation-reference requirements for mutations.
6. Use bounded pagination for collection endpoints and tenant-safe filters.
7. Return no raw database rows or internal exception messages.
8. Add MockMvc/security tests for missing, tenant-domain, invalid, inactive and unauthorized platform credentials.
9. Add positive/negative service integration tests and audit rollback assertions.
10. Document API examples and OpenAPI only after DTOs and actual mappings stabilize.

## Initial endpoint candidates

The first controlled slice should expose read-only platform operator/tenant metadata and support-grant governance only where the service contract is already complete. Tenant lifecycle mutations must retain confirmation, reason, permission and audit requirements. No endpoint should expose warehouse transactions or bypass tenant RBAC.

## Non-goals

- No public platform registration.
- No platform identity created through tenant bootstrap.
- No implicit support access to tenant operational data.
- No broad CRUD controller generation from database tables.
