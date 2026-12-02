# Platform Control-Plane HTTP API v1 Contract

**Status:** Partially implemented; bounded operator/tenant read routes and first governance command routes exist. This contract remains the acceptance target for unfinished HTTP negative tests and lifecycle idempotency verification.
**Namespace:** `/api/platform/v1`
**Security plane:** Platform operator JWT only. Tenant access tokens and tenant MFA assurance are never accepted as platform identity or assurance.
**Implementation baseline:** Platform security chain, production command adapters, bounded read projections, and first HTTP security tests exist; full endpoint-by-endpoint negative coverage and lifecycle idempotency verification remain open.

## 1. Non-negotiable boundary

- Every route is covered by the dedicated stateless `PlatformSecurityConfiguration` matcher for `/api/platform/v1/**`; no route is public.
- Controllers accept no actor/operator ID, tenant membership ID, role grant, permission list, MFA timestamp, or authority claim as trusted input.
- Actor identity is derived from `PlatformAuthenticatedPrincipal` in Spring Security. Existing application services already derive the actor from the security context for lifecycle, role governance and support-grant operations.
- Every application service rechecks current persisted platform permissions. Controller-level route authorization is supplementary, never the sole enforcement point.
- HIGH/CRITICAL permission checks require platform MFA freshness through `PlatformPermissionEvaluator`; tenant MFA must not satisfy this requirement.
- Fail closed for missing/inactive/unverified operators, stale MFA, permission lookup failures, audit failures, and malformed identities.
- Keep tenant JWT and platform JWT decoders, issuers, audiences, keys, principal types and security filter chains separate.

## 2. Read-only operator and tenant inventory

| Method + path | Permission | Contract |
|---|---|---|
| GET `/operators` | `PLATFORM_OPERATOR_READ` | Bounded page of platform operator metadata only: public ID, status, email-verification state, created/updated timestamps and effective role codes. No password hashes, MFA secrets, recovery material or token state. |
| GET `/operators/{operatorPublicId}` | `PLATFORM_OPERATOR_READ` | Same safe projection for one canonical UUID; unknown and inaccessible IDs return a generic not-found response. |
| GET `/tenants` | `PLATFORM_TENANT_READ` | Bounded page of tenant metadata; only columns approved for platform operations. |
| GET `/tenants/{tenantPublicId}` | `PLATFORM_TENANT_READ` | Safe tenant metadata projection; no customer/user/inventory data. |

Pagination contract:
- `page` defaults to 0; `size` defaults to 25 and is capped at 100.
- Sort keys are allowlisted server-side; clients cannot submit raw SQL column names or sort expressions.
- Response contains `items`, `page`, `size`, `totalElements`, and `totalPages`.
- Status filters are enum-validated and applied identically to count and content queries.
- Read projections must not return raw emails unless a separately reviewed privacy policy permits them; default to masked or operational identifiers.

Implemented and merged in PR #434: `PlatformControlPlaneReadService` and `PlatformControlPlaneController` provide persisted permission checks, canonical UUID detail lookup, status allowlists, bounded page sizes, matching count/content filters, and safe projections. The service selects only masked operator email plus active effective role codes; password hashes, MFA secrets, recovery material, and token state are excluded. MySQL 8.4 integration coverage and initial HTTP security tests are present. Full endpoint-by-endpoint negative coverage (including each permission-denial combination), lifecycle operation-reference conflict coverage, and end-to-end Platform MFA/login/bootstrap remain required.

## 3. Operator role governance

| Method + path | Permission | Existing service operation |
|---|---|---|
| POST `/operators/{operatorPublicId}/roles` | `PLATFORM_OPERATOR_ROLE_ASSIGN` | `PlatformOperatorRoleAdministrationService.assignRole` |
| DELETE `/operators/{operatorPublicId}/roles/{roleCode}` | `PLATFORM_OPERATOR_ROLE_ASSIGN` | `PlatformOperatorRoleAdministrationService.revokeRole` |

Request fields for assignment:
- `reason` (10–500 trimmed characters);
- `operationRef` (canonical UUID);
- `expiresAtUtc` (optional UTC timestamp);
- `roleCode` (path or body, canonical platform role code).

Revocation requires `reason` and `operationRef`.

Enforced service invariants must remain intact:
- no self-assignment or self-revocation;
- routine administration cannot assign or revoke `PLATFORM_OWNER`;
- target and actor must be active, verified platform operators;
- delegation ceiling: actor can delegate only permissions they currently hold;
- optional expiry must be in the future;
- audit is written in the same transaction as the assignment/revocation.

Do not add an endpoint to edit a role's permission set in this first API slice.

## 4. Tenant lifecycle governance

| Method + path | Permission | Existing service operation |
|---|---|---|
| POST `/tenants/{tenantPublicId}/lifecycle-transitions` with action `SUSPEND` | `PLATFORM_TENANT_SUSPEND` | `PlatformTenantLifecycleApplicationService.transition` |
| Same path with action `REACTIVATE` | `PLATFORM_TENANT_REACTIVATE` | Same service |
| Same path with action `CLOSE` | `PLATFORM_TENANT_CLOSE` | Same service |

Request fields:
- `action`: strict enum `SUSPEND`, `REACTIVATE`, or `CLOSE`;
- `reason`: 10–500 trimmed characters;
- `operationRef`: canonical UUID;
- `confirmation`: exact action-specific confirmation required by the lifecycle service.

Tenant ID is taken from the canonical path UUID, never from a second conflicting body field. Actor identity is never in the DTO. Preserve the existing transactional audit and lifecycle transition semantics.

Before exposing this route, implement and test duplicate `operationRef` semantics: a retried identical request must not duplicate a transition or audit event, and reusing the same reference with a different tenant/action/payload must be rejected. A unique database constraint alone is not a complete HTTP idempotency contract.

## 5. Support-grant governance and scoped read

| Method + path | Permission / scope | Existing service operation |
|---|---|---|
| POST `/support-grants` | `PLATFORM_SUPPORT_GRANT_CREATE` | `PlatformSupportGrantService.requestGrant` |
| POST `/support-grants/{grantPublicId}/approve` | `PLATFORM_SUPPORT_GRANT_APPROVE` | `approveGrant` |
| POST `/support-grants/{grantPublicId}/reject` | `PLATFORM_SUPPORT_GRANT_APPROVE` | `rejectGrant` |
| POST `/support-grants/{grantPublicId}/revoke` | `PLATFORM_SUPPORT_GRANT_REVOKE` | `revokeGrant` |
| GET `/tenants/{tenantPublicId}/support-grants/{grantPublicId}/metadata` | `PLATFORM_TENANT_METADATA_READ` plus approved `TENANT_METADATA_READ` grant | `PlatformSupportTenantMetadataReadService.read` |

Grant request body: tenant public ID, purpose, operation reference, start/expiry timestamps and requested scope enum list. Only `TENANT_METADATA_READ` is currently requestable because it is the only scope with a production consumer. The other schema enum values must remain rejected until dedicated consumer services and integration tests exist.

Approval must be performed by a different operator than the requester. The grant is time-limited to at most four hours. The consumer must re-evaluate current operator permission, MFA freshness, grant approval/status/window, tenant state, exact tenant binding and requested scope on every read. Do not create a support impersonation token or expose warehouse/customer/inventory records.

## 6. Error and response contract

Use a stable JSON error envelope:
- `code`: stable machine-readable code;
- `message`: safe generic public message;
- `correlationId`: request correlation identifier;
- `fieldErrors`: optional bounded validation errors.

Current implementation snapshot (source review 2026-12-02): `PlatformControlPlaneExceptionHandler.ApiError` currently serializes `code`, `message`, and `correlationId`. It does **not** serialize `fieldErrors`; the optional fieldErrors item above remains a target-contract proposal, not an implemented response field. The advice currently maps 400, 403, 404, 405, 409, 415, and 500. It does not itself map 401 or 429. The platform resource-server chain uses Spring `BearerTokenAuthenticationEntryPoint`; current HTTP security tests assert 401 status for missing/tenant-audience bearer tokens but do not establish a JSON body for those filter-chain responses. Those outcomes must be verified at the security-filter / abuse-control boundary before claiming the full recommended matrix is implemented.

Recommended HTTP mapping:
- 400 malformed UUID, invalid enum, invalid field or invalid confirmation;
- 401 missing/invalid platform authentication;
- 403 authenticated operator lacks current permission, MFA freshness or required grant;
- 404 resource absent or deliberately concealed;
- 409 state/version/idempotency conflict;
- 429 abuse-control throttle;
- 500 generic internal error without SQL, stack trace, secrets or authorization details.

Do not disclose whether a foreign tenant/operator/grant exists when doing so would reveal protected metadata. Do not echo bearer tokens, recovery codes, TOTP material, challenge/proof handles or raw authentication headers.

## 7. HTTP verification matrix (required per endpoint)

- No bearer token → 401; tenant JWT → 401; invalid platform JWT → 401.
- Authenticated platform principal without the required current permission → 403.
- Inactive/unverified operator, stale HIGH/CRITICAL MFA, or permission-store outage → deny.
- Actor identity spoofed in body/query/header → ignored or rejected; never overrides the SecurityContext principal.
- Malformed/non-canonical public IDs and invalid pagination/sort values → 400.
- Cross-tenant grant/metadata mismatch → generic denial/not-found with no data leak or audit bypass.
- Audit insert failure → entire mutation rolls back.
- Duplicate operation reference → verified idempotent replay or conflict, never duplicate side effects.
- Support metadata access without an approved active grant and current `PLATFORM_TENANT_METADATA_READ` permission → deny.
- All list endpoints: count and content predicates identical, bounded pagination, no unbounded collection responses.

## 8. Delivery order

1. Add controller DTOs and error mapping with no new business logic.
2. Implement operator/tenant read projections with permission checks, bounded pagination and MySQL tests.
3. Expose role governance and tenant lifecycle commands through existing application services; add idempotency semantics before enabling mutations.
4. Expose support-grant request/decision/revoke and metadata consumer endpoints.
5. Add HTTP integration tests for every row in the verification matrix.
6. Only then mark Platform HTTP API as implemented. Platform JWT remains disabled until key provisioning and operator bootstrap are separately approved.

**Current completion status (main after PR #434):** dedicated platform security chain, production controller adapters, operator/tenant safe read projections, role governance, tenant lifecycle commands, support-grant governance, and scoped metadata read adapter are present. PR #434's MySQL 8.4 read-projection integration tests and initial HTTP security tests are merged with Backend CI, CodeQL, OSV and authenticated DAST evidence. Remaining: full endpoint-specific negative matrix and per-permission denial coverage, lifecycle operation-reference conflict/idempotency coverage where still missing, complete validation/conflict error-envelope verification, and end-to-end Platform MFA/login/bootstrap. Platform JWT remains disabled by default; no operator account or credentials are provisioned.
