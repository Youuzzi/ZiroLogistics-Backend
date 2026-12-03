# Platform Support Grant Enforcement Audit

**Original audit baseline:** main at e33d16f (2026-11-29)
**Reconciled source checkpoint:** main at `56f98bdf9e42a54e34561b4a418bcb51cdedee2a` (latest merged WMS source baseline as of 2026-11-30; historical checkpoint. The 2026-12-04 audit still identifies `TENANT_METADATA_READ` as the only verified production support consumer.)
**Status:** A narrow production consumer exists for tenant metadata reads and is exposed through the platform v1 controller. This is not a general support-data API and does not certify other scopes.

## Verified implementation

- PlatformSupportGrantService provides request, separate approval/rejection and revocation. It checks active verified platform operators, persisted platform permissions, prevents self-approval, limits grant duration to four hours, locks grant/tenant rows for decisions, and writes audit events transactionally.
- PlatformSupportGrantAccessEvaluator enforces the authenticated operator, recent MFA, exact tenant, exact grant, approved status, start/expiry window, non-revocation, active tenant/operator, and requested scope. It locks the relevant rows and writes a durable access audit in the caller's transaction.
- PlatformSupportTenantMetadataReadService is the only verified production consumer. It reads a deliberately limited set of tenant metadata columns after authorization, in the same transaction.
- The support grant itself is not sufficient authority: every consumer must also check the operator's current persisted platform permission. The metadata consumer requires PLATFORM_TENANT_METADATA_READ at read time so permission/role revocation takes effect immediately.
- No warehouse inventory, customer identity, financial, or mutation capability is implied by this scope.

## Remaining gaps

1. Platform v1 HTTP routes now expose support-grant request/approval/rejection/revocation and the scoped metadata read through the platform control-plane controller (#420, #428). The platform security chain remains separately gated by platform JWT configuration. This route presence is not evidence that every endpoint has exhaustive negative HTTP/DAST coverage.
2. TENANT_CONFIGURATION_READ, INTEGRATION_DIAGNOSTICS_READ, and TENANT_AUDIT_METADATA_READ have no production consumer. They must remain unavailable until each receives a dedicated read-only service, a scope-to-platform-permission mapping, and positive/negative MySQL tests.
3. The current evaluator intentionally denies scopes without an explicit permission mapping. Do not replace this with a generic tenant-data proxy.
4. Verify permission revocation, grant revocation/expiry, wrong operator, wrong tenant, wrong scope, inactive tenant/operator, stale MFA, database failure, audit failure, and concurrent revoke/read behavior in integration tests before declaring P0.3 complete.

## Required consumer contract

Every future consumer must:
- resolve tenant identity from a persisted tenant record, never trust an internal tenant ID from the caller;
- require an authenticated, active, email-verified platform operator and recent MFA;
- check the operator's current persisted platform permission on every request;
- require an approved grant for that exact tenant, operator, scope, and time window;
- fail closed on missing, expired, revoked, mismatched, inactive, or unreadable authorization data;
- expose only the approved read-only fields and never infer write or impersonation authority;
- lock/consistently read grant and tenant state through the scoped read transaction;
- write actor, tenant, grant, scope, operation reference, and timestamp to the platform audit trail without logging tenant payloads.

This audit records a source-level implementation boundary, not a runtime security certification. The metadata consumer has MySQL integration coverage and evaluator failure-path unit coverage. Platform API route coverage has been extended (#428), and bounded operator/tenant inventory reads were merged in #434. Exact-head Backend CI, DAST, CodeQL and full regression evidence remain required for any new changes. P0.3 is still PARTIAL.
