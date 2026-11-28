# Platform Support Grant Consumer Enforcement Gap

**Baseline:** `main` at `cd4026d7add5573c56faac89f9aa1059d9ba0e9c` (2026-11-28)
**Status:** Source inventory finding; no tenant-data access endpoint is certified by this review.

## Verified governance foundation

`PlatformSupportGrantService` implements request, approval/rejection and revocation. It requires an authenticated platform principal and persisted platform permissions; prevents the requester from approving their own request; requires an active tenant for approval; constrains the allowed scopes; limits the grant window to four hours; and writes platform audit events in the same transaction.

The governance migration and service tests cover lifecycle and persistence behavior.

## Confirmed integration gap

A repository code-search inventory for `platform_support_grants`, `platform_support_grant_scopes`, and the scope code `TENANT_METADATA_READ` found production references only in the migration and `PlatformSupportGrantService` (plus tests/docs). No production tenant-data consumer currently reads or enforces an approved grant. The grant lifecycle therefore must not be interpreted as granting effective tenant-data access today.

This is an integration gap, not evidence of an existing cross-tenant disclosure.

## Required enforcement contract before any support-data consumer ships

Every consumer must:
1. Require an authenticated, active, email-verified platform operator.
2. Resolve the requested tenant from the persisted tenant record; never trust a caller-supplied internal tenant ID.
3. Require an approved grant for that exact tenant and operator, with the requested scope.
4. Enforce `starts_at <= now < expires_at`, `revoked_at IS NULL`, and active tenant state at the point of access.
5. Fail closed on missing, expired, revoked, mismatched, or unreadable grant data.
6. Restrict returned data to the approved read-only scope; no operational inventory or mutation access is implied.
7. Re-check authorization on every request rather than caching approval beyond grant expiry/revocation.
8. Audit support access with actor, tenant, grant, scope, operation reference and timestamp; do not log sensitive tenant payloads.
9. Test tenant mismatch, wrong operator, wrong scope, not-yet-active, expired, revoked, inactive tenant, permission revocation and database failure.
10. Ensure the consumer and authorization check share a transaction/consistent snapshot where required to prevent a revoke/access race.

## Implementation sequencing

Build a reusable, fail-closed grant evaluator and tests first. Wire it only into explicit platform support read endpoints after their data contracts are defined. Do not add a generic tenant-data proxy or permit writes. Keep the current grant scopes as the maximum authority.

## Evidence limitations

This review is a repository source inventory. It does not execute MySQL, and it does not establish a runtime data leak. The production consumer gap is based on the absence of production references to the grant tables/scope codes in the current source search.
