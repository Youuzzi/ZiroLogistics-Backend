# Platform API Error Boundary Follow-up — 2026-11-30

**Source checkpoint:** `34d5f88cc9e4474ba1a5bb04e8519d4011a74172`.
**Implementation:** PR #446.
**Scope:** Safe HTTP error mapping for the WMS-local platform control-plane API.

The platform controller advice already maps selected validation, authorization, conflict, not-found and persistence failures to a response containing a stable error code, generic message and correlation ID. Unlike the tenant WMS advice, it had no generic fallback for an unexpected exception and did not explicitly map several common MVC binding/media-type failures.

PR #446 adds:
- generic unexpected-exception mapping to a non-disclosing `INTERNAL_ERROR` response with correlation ID;
- explicit 400 mapping for constraint violations and path/query type mismatches;
- explicit 415 mapping for unsupported request content type;
- explicit 405 mapping for unsupported HTTP method;
- unit coverage for unexpected exception redaction/correlation and MVC error statuses.

The change is limited to the platform controller advice and its tests. It does not alter platform permissions, authentication, tenant WMS error semantics, endpoint success shapes or database behavior. Full Backend CI, CodeQL, OSV and authenticated DAST remain required before merge.
