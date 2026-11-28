# Tenant Isolation Verification — Wave 2 Execution Scope

**Baseline:** `main` at `cd4026d7add5573c56faac89f9aa1059d9ba0e9c` (2026-11-28)
**Status:** Verification scope only; not a certification and not evidence that untested paths are vulnerable.

## Existing evidence retained

The current security baseline explicitly remains PARTIALLY VERIFIED. The 2026-11-27 source reviews cover selected warehouse/location, inventory master data/projections, inbound, transfers, shipping, picking and packing paths. Those reviews found tenant predicates and parent/child ownership checks in the inspected paths, but did not establish universal route-to-query coverage.

## Wave 2 priority

1. Enumerate every WMS controller mapping and bind it to its application-service entry point.
2. For each mapping, trace all request-supplied public IDs through service lookups and SQL statements.
3. Give priority to mixed-tenant parent/child references, mixed-tenant bulk IDs, serial/lot/item/location relationships, and workflow transition endpoints.
4. Trace search, filter, count, pagination, export and reporting queries independently from detail queries.
5. Identify scheduled workers, email/outbox workers, command runners and direct service entry points; document how each obtains tenant context.
6. Verify tenant activation, membership revocation and permission changes under concurrent operations.
7. Add negative MySQL/Testcontainers tests for any path without existing evidence. Reuse current tests where they already prove the exact boundary; do not duplicate by class-name inference.

## Evidence rules

Each route/query pair must be labelled HTTP boundary verified, MySQL integration verified, service boundary verified, source reviewed, or not covered. A test must identify the tenant A principal, tenant B resource, operation, expected non-disclosing result, and absence of mutation. Do not treat a generic 403/404 test as proof unless it exercises the real route and persistence query.

## Explicit non-goals

- No broad SQL rewrite without a demonstrated defect.
- No change to tenant identity derivation or authorization semantics without a focused design and tests.
- No assertion of a vulnerability based only on missing test coverage.
- No changes to applied Flyway migrations for audit-only work.

## Exit criteria

A controller-to-query matrix covers all current mappings; high-risk nested and bulk cases have real MySQL negative tests; asynchronous execution identities are explicit; any confirmed issue has a focused remediation PR; and the canonical assurance statement remains conservative until all in-scope paths are verified.
