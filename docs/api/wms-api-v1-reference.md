# ZiroLogistics WMS v1 API Reference

**API prefix:** `/api/wms/v1`
**Checkpoint:** Reconciled against mainline `02f3f73523d960c1cf781d82b9873140d627241c` on 2026-12-05. The source inventory contains 21 production controllers and 145 source mapping annotations (CAP-010); this is not a runtime mapping dump. PlatformControlPlaneController has 12 route methods.
**Status:** Compatibility-oriented reference. Endpoint families are inventoried, but this document does not claim that every workflow is fully implemented, end-to-end verified, or production-ready.

## Runtime and API boundary

The WMS application is the supported backend runtime. HTTP controller registration depends on runtime security configuration. The frontend must not assume routes are anonymously available or that route existence implies deployment enablement.

The API is tenant-scoped. Tenant identity is resolved from the authenticated principal and active membership, not from a client-supplied tenant ID. Frontend route guards and hidden controls are UX only; server-side authentication and permission checks remain authoritative.

## Endpoint families

| Area | Route family |
|---|---|
| Authentication | `/auth` |
| Invitations | `/invitations` |
| Tenant profile | `/tenants/current/profile` |
| Roles and permissions | `/tenants/current/roles`, `/permissions`, `/memberships/{membershipPublicId}/roles` |
| Warehouse/location | `/tenants/current/warehouses` |
| Item master data | `/tenants/current/items`, `/item-categories`, `/uoms` |
| Inventory | `/tenants/current/inventory` |
| Inbound/putaway | `/tenants/current/inbound-receipts`, `/putaway-tasks` |
| Outbound/fulfillment | `/tenants/current/outbound-shipments`, `/picking-tasks`, `/packing-sessions`, `/shipping` |
| Transfers | `/tenants/current/stock-transfers` |
| Inventory control | `/tenants/current/stock-counts`, `/inventory-adjustments` |
| Replenishment | `/tenants/current/replenishment-rules`, `/replenishment-tasks` |
| Reporting | `/tenants/current/reports/operational-summary` |

Use the controller inventory and endpoint-specific contracts when implementing a particular screen. The family list is a navigation aid, not a complete method/path/schema listing.

## Authentication and access

The tenant authentication flow uses credential verification followed by tenant selection and issuance of a tenant-bound access token. Protected routes require an authenticated tenant context and persisted permissions.

The current anonymous POST allowlist, when anonymous authentication routes are enabled by configuration, is limited to:
- `POST /auth/credentials`
- `POST /auth/tenant-selection`
- `POST /auth/password-reset-requests`
- `POST /auth/password-resets`
- `POST /auth/email-verification-requests`
- `POST /auth/email-verifications`
- `POST /invitations/acceptances`

This list is relative to the API prefix above. Invitation issuance and operational routes require authentication and authorization. Configuration defaults are restrictive; consult the runtime config and deployment guide before assuming a route is enabled.

## Authorization and tenant boundaries

- Effective permission state is resolved server-side from persisted membership, role and permission records.
- Tenant IDs must not be trusted from request bodies or client state.
- Public resource IDs must be resolved within the authenticated tenant.
- Tenant Owner is not automatically granted inventory-posting rights.
- Never use frontend permission checks as a substitute for API authorization.

## Request conventions

- Public identifiers are used for client-facing resource references; internal database IDs are not API identifiers.
- Quantities use decimal semantics and may be validated with domain-specific precision. Do not convert inventory quantities to JavaScript binary floating-point for arithmetic; use decimal-safe handling.
- Some workflow commands require expected version values for optimistic concurrency.
- Commands with idempotency guarantees use command-specific request identifiers. POST alone does not imply idempotency.
- Request bodies are validated at the controller boundary where source inspection confirms `@Valid`; always handle server validation errors in the UI.

## Response compatibility

The v1 API does not use one universal response envelope. Responses include endpoint-specific objects, maps, lists, simple lists, and no-content results. Most successful controller operations return HTTP 200, including some POST commands; selected identity operations return 204.

Preserve existing keys, shapes, and success status codes. Do not assume all creates return 201, or wrap every result in `data/meta/error`. API compatibility changes require a separately reviewed decision.

## Error handling

For exceptions handled by `WmsAuthenticationExceptionHandler`, the WMS tenant API error body is `{code,message}` (no correlationId). The resource-server filter chain separately uses Spring's `BearerTokenAuthenticationEntryPoint`; current HTTP boundary tests assert filter-chain 401 status but do not establish a JSON body for that path. Advice mappings include:
- 400 `INVALID_REQUEST` for malformed/invalid input and `INVALID_ACTION_TOKEN` for rejected identity action tokens
- 401 `AUTHENTICATION_FAILED` for credential/JWT exceptions that reach the MVC advice; filter-chain 401 body is not established by this contract
- 403 `ACCESS_DENIED` for authorization denial
- 404 `RESOURCE_NOT_FOUND` for confirmed missing tenant-scoped resources
- 409 `REQUEST_CONFLICT` for workflow, version, or integrity conflicts
- 415 `UNSUPPORTED_MEDIA_TYPE` for unsupported request content types
- 500 `INTERNAL_ERROR` for unexpected server failures with redacted public messages

The platform control-plane API under `/api/platform/v1` has a separate advice and error body `{code,message,correlationId}`; do not assume it shares the WMS tenant error envelope.

Implement UI behavior from the actual endpoint contract and error code, not solely from status codes. Never display internal exception messages as user-facing text.

## Pagination and list bounds

Collection bounds and pagination vary by endpoint. Inventory balances/ledger use page objects (default page 0, size 50; maximum size 200). Warehouse, nested location and item listing have opt-in page objects (maximum size 100); when both page and size are omitted, legacy capped arrays remain in effect (warehouse 200, locations 500, items 500). Role and stock-transfer lists accept page/size (default 0/200; maximum 200) but return bare arrays without totals. Platform operator/tenant reads are separate control-plane page objects (default 0/25; maximum 100). Many workflow lists remain fixed-cap arrays (commonly 200), while selected master-data lists are capped at 500. Fixed limits do not provide continuation metadata. Do not assume every list shares the same query or response shape or that a capped array is complete.

## Scheduling and time-zone limitation

Inbound `expectedAt`, outbound `scheduledAt`, putaway `plannedAt`, and inter-warehouse transfer `scheduledAt` fields currently use `LocalDateTime` in the inspected request contracts. This type carries no offset or timezone. The tenant-local interpretation, DST gap/overlap policy, and conversion/storage semantics are not yet finalized. The fields are persisted into timezone-free MySQL `DATETIME(6)` columns without attaching an offset.

**Frontend must not silently treat these values as UTC instants.** Scheduling UI integration is blocked on an explicit backend contract decision or a clearly agreed temporary interpretation recorded with the implementation.

## Modules listed are not full workflow certification

Warehouse, item/UOM, inventory, receiving, putaway, transfers, stock count, adjustments, replenishment, picking, packing, shipping and reports are present in the backend domain/controller inventory. A listed module does not mean all workflow branches, exception paths, authorization combinations, UI states, or operational controls are complete.

## Verification boundaries

The current backend has selected source reviews, unit and HTTP tests, MySQL integration tests, and PR CI evidence. Mainline includes PR #536 authenticated C1 HTTP boundary evidence, PR #537 reporting MySQL A/B isolation evidence and PR #544 adversarial Argon2 tags/60-minute CI timeout. PR #530 was closed without merge and is not mainline evidence. This reference is not a complete route-to-query verification, an exhaustive serialization contract, a generated OpenAPI specification, a penetration-test report, or a production-readiness declaration.

## Frontend integration approach

Use synthetic data initially and separate mock repositories from API adapters. Keep UI state and workflows decoupled from transport so mock-to-API replacement does not require redesign. For each integrated endpoint, record the method/path, permission, request DTO, response shape, errors, pagination, concurrency/version requirements, and test evidence in an endpoint-specific integration note.
