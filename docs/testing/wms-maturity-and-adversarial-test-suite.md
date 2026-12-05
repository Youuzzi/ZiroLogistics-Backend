# WMS Maturity and Adversarial Test Suite

**Status:** Executable baseline; refreshed against main `02f3f73523d960c1cf781d82b9873140d627241c` on 2026-12-05
**Scope:** Existing WMS capabilities on the current `main` branch
**Purpose:** Find and reproduce security, tenant-boundary, workflow, inventory, transaction, and API-contract gaps before adding new product capability.

This is a repeatable adversarial regression gate, not a scanner that can prove the absence of every defect. It combines HTTP boundary tests with real MySQL 8.4 persistence tests. Every result must state the exact behavior and evidence boundary exercised.

## 1. Run the suite

Run only tests tagged as adversarial:

```bash
mvn -Pwms-adversarial verify
```

The Argon2 benchmark and concurrency probes are tagged `adversarial` but also have explicit opt-in system-property guards. To actually execute both probes, use:

```powershell
.\mvnw.cmd "-Dmaven.resolver.transport=wagon" -Pwms-adversarial "-Dwms.argon2.benchmark=true" "-Dwms.argon2.concurrency=true" "-Dtest=WmsArgon2idBenchmarkTest,WmsArgon2idConcurrencyTest" test
```

Without both properties, Surefire may report the classes as selected but the test methods are skipped. Do not treat `Tests run: 0` or skipped probes as a pass.

Run the complete existing test suite:

```bash
mvn verify
```

The adversarial profile uses JUnit 5 tag filtering. It does not replace the normal test suite or silently change default Maven test selection. Testcontainers integration tests are skipped when Docker is unavailable; a skipped test is not a passing security result. CI must run with Docker available for MySQL-backed evidence.

## 2. Initial executable baseline

The initial profile reuses existing high-value tests rather than creating a duplicate mega-test or copying fixtures into a second framework.

| Test class | Adversarial dimensions | Evidence boundary |
|---|---|---|
| `WmsInventoryMasterDataTenantIsolationMySqlIntegrationTest` | Foreign-tenant parents and nested identifiers; cross-tenant mutation rejection | Real MySQL persistence and service behavior for covered inventory master-data paths |
| `WmsOutboundShipmentMySqlIntegrationTest` | Shipment/line ownership, nested identifiers, mixed-tenant bulk inputs, reservation integrity, partial release, concurrent transitions, packing/shipping dependencies | Real MySQL workflow and persistence paths covered by individual tests |
| `WmsStockCountMySqlIntegrationTest` | Snapshot/freeze, reservation and transfer interactions, blind/open count visibility, recount, serial identity, four-eyes approval, linked adjustment posting, cancellation, concurrency, tenant and parent-child boundaries | Real MySQL lifecycle and persistence paths covered by individual tests |
| `WmsOperationalReportingMySqlTenantIsolationTest` | Tenant A/B reporting isolation across tested aggregates | Real MySQL reporting queries and aggregate scope covered by fixtures |
| `WmsLivePermissionRevocationMySqlIntegrationTest` | Live permission and membership revocation behavior | Real MySQL-backed authorization state and service enforcement |
| `WmsClosedTenantMembershipRevocationMySqlIntegrationTest` | Closed-tenant and revoked-membership access denial | Real MySQL-backed tenant lifecycle and membership state |
| `MySqlWmsEmailOutboxStorageAdapterIntegrationTest` | Concurrent disjoint claims, `SKIP LOCKED`, lease recovery fencing, retry and dead-letter transitions | Real MySQL 8.4 persistence/transaction behavior; SMTP delivery itself is not exercised |
| `WmsStockCountPackingHttpBoundaryTest` | Stock-count and packing authentication, permission denial, principal forwarding, mutation DTO validation | MockMvc HTTP adapter/security boundary with mocked application services; not proof of persisted authorization or SQL isolation |
| `WmsPickingPutawayHttpBoundaryTest` | Picking/putaway plus shipping/adjustment high-risk command authentication, principal forwarding and permission denial | MockMvc HTTP boundary with mocked application services; included in normal suite, not tagged for the focused adversarial profile |
| `WmsAdjustmentShippingHttpBoundaryTest` | Anonymous list/mutation denial for adjustment and shipping routes | MockMvc unauthenticated-denial boundary with mocked application services; included in normal suite, not tagged for the focused adversarial profile |
| `WmsEmailOutboxDeliveryWorkerTest` | SMTP failure retry behavior, recipient/token validation, expiry handling, and ambiguous `markSent` persistence failure | Unit-level worker orchestration with mocked persistence and mail delivery; not proof of SMTP provider delivery or database lease behavior |

The stock-count/packing HTTP boundary tests and SMTP delivery worker unit test are now included in the focused profile. Their evidence remains deliberately bounded: the HTTP tests use mocked application services, while the worker unit test uses mocked persistence and mail delivery.

This is a bounded slice, not a declaration that all WMS modules have adversarial coverage. PR #536 merged the authenticated C1 HTTP boundary follow-up for picking, putaway, shipping and adjustment; PR #544 tagged the opt-in Argon2 benchmark/concurrency probes and raised Backend CI timeout from 25 to 60 minutes. The HTTP boundary tests added by #536 are part of the normal test suite; they are not all members of the focused `wms-adversarial` tag selection.

## 3. Required adversarial dimensions

Every module is progressively tested against these dimensions where applicable:

1. **Authentication:** missing, malformed, expired, wrong-purpose, revoked, stale-version, and wrong-audience credentials.
2. **Tenant isolation:** foreign tenant IDs in path, query, body, nested parent/child relations, bulk lists, exports, and aggregate queries; same public ID under another tenant; cross-tenant object substitution.
3. **Authorization:** missing permission, changed role, disabled user, revoked membership, closed tenant, permission risk and separation-of-duties boundaries.
4. **Workflow state:** illegal transition, stale state, duplicate command, replay, out-of-order command, cancel/reopen/reversal, partial completion, and terminal-state mutation.
5. **Inventory integrity:** reservation races, over-allocation, negative availability, duplicate movement, serial/lot ownership, source/destination freeze, and reconciliation invariants.
6. **Concurrency:** simultaneous start/approve/post/cancel/release, lock ordering, optimistic conflicts, duplicate delivery, and stale worker completion.
7. **Atomicity and audit:** injected failure around persistence boundaries; verify all-or-nothing business writes and durable audit/outbox semantics.
8. **API contract:** invalid/boundary DTOs, content types, 401/403/404/409 semantics, pagination/filter combinations, response leakage, and idempotency.
9. **Workers:** tenant context propagation, lease fencing, retry/backoff, poison messages, dead-letter, duplicate delivery, and restart recovery.
10. **Platform/MFA:** strict tenant/platform identity separation, grant expiry/revocation, factor enrollment, recovery-code reuse, step-up freshness and action binding.

Not every dimension applies to every module. Module contracts and risk classification determine applicable cases.

## 4. Test design rules

- Prefer real MySQL 8.4 Testcontainers for tenant isolation, database constraints, locking, rollback, inventory and worker persistence.
- Use HTTP slice tests for routing, authentication adapters, DTO validation and status/error mapping. Mocked services are not proof of application authorization or database isolation.
- Every negative test asserts both expected denial/failure and absence of forbidden side effects.
- Concurrency tests coordinate competing operations and assert final persisted state, not just an error response.
- Tests use isolated databases/fixtures and never production credentials, live customer data or destructive shared environments.
- A skipped test, mocked test, source-only review or happy path must not be promoted to stronger evidence than it provides.
- Add a regression test before or alongside every confirmed defect fix; keep it after the fix.
- Do not invent business semantics. Unapproved cancellation, valuation, negative-stock, approval and reversal rules become decision gates.
- Line/branch coverage is not a substitute for security and workflow evidence.

## 5. Gap classification and remediation loop

Record each discovered scenario in the master gap register as:

- **CONFIRMED GAP:** a reproducible test demonstrates a defect or missing control.
- **VERIFICATION GAP:** implementation exists, but required scenario/evidence is absent or incomplete.
- **PASS WITH BOUNDARY:** exact test passed; record module, path, fixture and limitations.
- **DECISION REQUIRED:** expected behavior depends on product, business or security policy.

Remediation loop:

1. Derive scenarios from API contracts, permission crosswalks, domain state machines, persistence relationships and existing audit findings.
2. Add a failing adversarial test for a demonstrated defect, or record why the scenario cannot yet be asserted.
3. Reproduce and isolate root cause; never weaken assertions just to make CI green.
4. Fix the smallest responsible layer and add adjacent regression cases where needed.
5. Run focused tests, adversarial profile, full regression, security scans and DAST as applicable.
6. Update capability audit and master gap register with evidence and limitations.
7. Merge only after required checks pass. A PR is not closure; merged mainline evidence is.

## 6. Expansion order

Prioritize and parallelize only non-overlapping modules:

1. Tenant isolation and authorization: shipment allocation, packing parent-child/bulk paths, reporting filters, membership lifecycle.
2. Inventory/workflow integrity: inbound, putaway, reservation, picking, packing, shipping, transfer, adjustment, replenishment, stock count.
3. MFA and identity: enrollment/recovery/step-up action binding, freshness, replay and revocation.
4. Worker reliability: tenant propagation, retry, lease fencing, idempotency and restart recovery.
5. API contract and master data: route-to-query evidence, pagination/filter semantics, supplier/customer/carrier ownership and lifecycle.
6. Platform administration: platform identity, operator lifecycle, support-grant enforcement, MFA and audit boundaries.

A module may be called mature only when applicable adversarial dimensions have explicit evidence or an approved decision gate. This is not a blanket certification of the entire WMS.


## 7. Mainline execution notes — 2026-12-05

- Baseline: `02f3f73523d960c1cf781d82b9873140d627241c`.
- PR #536 merged authenticated C1 HTTP boundary tests for picking, putaway, shipping and adjustment.
- PR #544 merged `@Tag("adversarial")` on `WmsArgon2idBenchmarkTest` and `WmsArgon2idConcurrencyTest`, and raised `.github/workflows/ci.yml` timeout to 60 minutes.
- Backend CI runs the normal `wms-runtime` verification profile. The Argon2 probes remain opt-in because of their `@EnabledIfSystemProperty` guards; supply both system properties to execute them.
- Mainline Backend CI passed 822 tests (0 failures, 0 errors, 2 skips; both skips are the opt-in Argon2 benchmark/concurrency probes), then completed full package, entry-point verification and Docker image build. CodeQL and dependency submission passed. PR #544 authenticated DAST passed on its PR head.
