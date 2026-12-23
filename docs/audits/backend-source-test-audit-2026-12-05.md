# Backend source and test audit — 2026-12-05

**Source baseline:** `main` at `02f3f73523d960c1cf781d82b9873140d627241c` (PR #544 merged).
**Audit mode:** source-first. The complete repository tree and Java file inventory were enumerated before documentation review; all 21 production controllers and their route annotations were inspected, along with focused production/test source across Stage 16, identity, inventory, workflow, reporting, API and worker paths.
**Status:** active audit checkpoint, not a production-readiness certification. The 231 production and 170 test Java paths are inventoried, but exhaustive file-by-file reading of every remaining class and test is still in progress; this document must not be read as a claim that all 401 files have already been fully reviewed.

## 2026-12-06 post-baseline refresh

Workspace HEAD is `bee95bca6fb90419b0594e3071cf5315a7ffcade`; the current inventory is 231 production Java files and 172 test Java files. All current production and test files compile under the Spring Boot 4.2.0 migration. The initial post-upgrade `clean verify` completed with 824 tests. After the follow-up proof-lifetime regression was added, the latest `mvn -Pwms-runtime clean verify` completed with 826 tests, 0 failures, 0 errors, and 305 skipped. Docker was unavailable, so MySQL/Testcontainers coverage is not verified by this local run. The separate [full audit checkpoint](backend-full-audit-2026-12-06.md) records file review boundaries; compilation and test execution are not equivalent to file-by-file semantic review.

## 1. Repository inventory

The recursive Git tree at the source baseline was complete (not truncated).

| Area | Count |
|---|---:|
| All repository blobs | 593 |
| Production Java under `src/main/java` | 231 |
| Test Java under `src/test/java` | 170 |
| Files under `docs/` | 132 |
| Markdown files under `docs/` | 130 |
| WMS Flyway migrations | 37 (V1–V37) |
| Production controller files | 21 |
| Source mapping annotations recorded by CAP-010 | 145 |

The 170 figure is test source files, not test methods or passed test cases. The 145 figure is a source-annotation inventory, not a live Spring MVC runtime mapping dump.

### Controller-to-test inventory

The following is a test-file linkage inventory, not a claim that every mapping has a complete positive/negative/runtime contract.

| Production controller | Related test evidence |
|---|---|
| `WmsInventoryAdjustmentController` | `WmsAdjustmentShippingHttpBoundaryTest`; manual/count-linked MySQL lifecycle evidence in `WmsStockCountMySqlIntegrationTest` |
| `WmsRoleManagementController` | `WmsRoleManagementControllerHttpTest`, `WmsRoleManagementHttpAuthBoundaryTest`, `WmsRoleManagementServiceTest` |
| `WmsInvitationController` | `WmsInvitationHttpAuthBoundaryTest`, `WmsInvitationAcceptanceMySqlIntegrationTest`, `WmsTenantInvitationServiceTest` |
| `WmsInboundReceivingController` | `WmsInboundOutboundHttpAuthBoundaryTest`, `WmsInboundReceivingMySqlIntegrationTest` |
| `WmsInventoryController` | `WmsInventoryHttpAuthBoundaryTest`, `WmsInventoryPostingMySqlIntegrationTest`, `WmsInventoryPostingServiceTest` |
| `WmsInventoryMasterDataController` | `WmsInventoryMasterDataServiceTest`, `WmsInventoryMasterDataTenantIsolationMySqlIntegrationTest` |
| `WmsOutboundShipmentController` | `WmsInboundOutboundHttpAuthBoundaryTest`, `WmsOutboundShipmentMySqlIntegrationTest` |
| `WmsPackingManagementController` | `WmsStockCountPackingHttpBoundaryTest`, `WmsOutboundShipmentMySqlIntegrationTest` |
| `WmsPickingManagementController` | `WmsPickingPutawayHttpBoundaryTest`, `WmsOutboundShipmentMySqlIntegrationTest` |
| `PlatformControlPlaneController` | `PlatformControlPlaneHttpSecurityTest`, `PlatformControlPlaneControllerTest`, `PlatformControlPlaneReadServiceMySqlIntegrationTest`, platform role/support/lifecycle service tests |
| `WmsPutawayManagementController` | `WmsPickingPutawayHttpBoundaryTest`, `WmsPutawayManagementMySqlIntegrationTest` |
| `WmsReplenishmentPlanningController` | `WmsReplenishmentHttpBoundaryTest`, `WmsReplenishmentPlanningMySqlIntegrationTest` |
| `WmsReplenishmentTaskController` | `WmsReplenishmentConcurrencyMySqlIntegrationTest`, `WmsReplenishmentTenantBoundaryTest`, replenishment MySQL planning/task coverage |
| `WmsOperationalReportingController` | `WmsOperationalReportingHttpBoundaryTest`, `WmsOperationalReportingMySqlTenantIsolationTest`, query-scope tests |
| `WmsAuthenticationController` | `WmsAuthenticationControllerHttpTest`, `WmsAuthenticationControllerTest`, `WmsCredentialAuthenticationMySqlIntegrationTest` |
| `WmsPasswordChangeController` | `WmsPasswordChangeControllerHttpTest`, `WmsPasswordManagementMySqlIntegrationTest` |
| `WmsShippingManagementController` | `WmsAdjustmentShippingHttpBoundaryTest`, `WmsOutboundShipmentMySqlIntegrationTest` |
| `WmsStockCountManagementController` | `WmsStockCountMySqlIntegrationTest`, `WmsStockCountPackingHttpBoundaryTest` |
| `WmsTenantProfileController` | `WmsTenantProfileControllerHttpTest`, `WmsTenantProfileRequestParsingHttpTest`, `WmsTenantProfileMySqlIntegrationTest` |
| `WmsInterWarehouseTransferController` | `WmsInterWarehouseTransferControllerHttpTest`, `WmsInterWarehouseTransferHttpAuthBoundaryTest`, transfer coverage in `WmsOutboundShipmentMySqlIntegrationTest` |
| `WmsWarehouseController` | `WmsWarehouseControllerHttpTest`, `WmsWarehouseTenantIsolationMySqlIntegrationTest`, `WmsWarehouseManagementServiceTest` |



### Java file distribution by major area

| Area | Production Java | Test Java |
|---|---:|---:|
| Security | 69 | 50 |
| Platform | 42 | 31 |
| Identity | 38 | 16 |
| Authorization | 21 | 8 |
| Tenancy | 20 | 7 |
| Inventory | 6 | 7 |
| Replenishment | 5 | 5 |
| Other operational modules | 30 | 46 |
| **Total** | **231** | **170** |

The operational test grouping includes migration, warehouse, transfer, reporting, inbound/outbound, putaway, stock count and runtime integration suites.

## 1.1 File-review progress (explicit boundary)

- **Repository tree:** complete recursive tree, 593 blobs; no truncation.
- **Production controller inventory:** all 21 controller files inspected; source mapping annotations and handler method shapes inventoried (145 mapping annotations). This is not a live Spring MVC runtime dump.
- **Deep source review completed in this checkpoint:** tenant membership/permission resolution; tenant MFA enrollment/reauthentication and step-up persistence; platform permissions, support-grant lifecycle/consumer and control-plane routes; WMS identity invitation/acceptance/email verification/password lifecycle; inventory reservation/posting; putaway and replenishment assignment paths; outbound allocation; platform reads; reporting; error advice; pagination and temporal helpers; email outbox worker.
- **Test review completed in this checkpoint:** focused test suites for tenant access/role policy, platform control-plane/support grants, identity, MFA storage/enrollment, inbound, inventory, putaway, replenishment, stock count, outbound/picking/packing, warehouse and reporting were inspected for their explicit cases. The full test-file-by-test-file review and the remaining production class review are still open.
- **Completion rule:** no package is marked complete until every in-scope production file and test file has been reviewed, route/query/test linkage has evidence, and uncovered gaps have been registered. A filename or test count is not evidence of behavior.

## 2. Status vocabulary and evidence boundary

- **SOLID (bounded):** the inspected source path has a coherent implementation and relevant regression evidence for the named behavior. This does not certify adjacent routes or untested deployment conditions.
- **PARTIAL:** useful implementation exists, but one or more required end-to-end links or acceptance gates are absent.
- **GAP:** a required service, route, lifecycle transition or enforcement consumer was not found in current production source.
- **VERIFY:** source indicates a likely contract/runtime issue, but an integrated test or explicit product rule is still required.
- **NOT VERIFIED:** the repository evidence is insufficient to make a safe completion claim.

All statements below refer to the stated mainline commit. A class, schema table, unit test, or passing CI run is not by itself proof of an end-to-end capability.

## 3. Priority 0 — security, identity and tenant integrity

### P0.1 Tenant MFA end-to-end — PARTIAL

**Present in production source and tests**
- Opt-in tenant factor runtime configuration; disabled by default.
- TOTP enrollment start/confirmation orchestration, password reauthentication grants, factor lifecycle persistence and TOTP replay protection.
- Recovery codes are generated and their digests are persisted atomically with factor activation.
- Step-up challenge and proof storage adapters enforce digest-only persistence, exact user/tenant/membership/credential-version/purpose binding, expiry, transaction ownership and one-time concurrent consumption.
- MySQL integration tests exist for factor lifecycle, reauthentication grants, recovery-code storage, replay protection, challenge storage, proof storage and throttling.

**Confirmed missing integration**
- No tenant MFA HTTP controller was found.
- No production orchestrator consumes the step-up challenge/proof ports.
- The proof storage adapter is not wired into an application action service; its tests prove storage behavior, not protected-command enforcement. V36 expands the proof/challenge purpose allowlist for C1 operations and its migration comment explicitly expects outer workflow commands to consume a proof, but no such production consumer was found.
- Recovery-code storage has persistence/consumption primitives, but no complete recovery-code authentication/recovery user flow was found.
- No complete factor revocation/disable user flow was found.
- `WmsTenantPermissionRiskRegistry` marks C1 permissions as requiring fresh MFA, but the tenant membership/access and workflow action paths do not consume that metadata or a trusted MFA proof. `WmsAuthenticatedPrincipal` and tenant access JWT do not carry a verified MFA state.

**Conclusion:** enrollment foundations and persistence are real; tenant MFA login, recovery, step-up and C1 action enforcement are not complete. Do not mark P0.1 complete.

### P0.2 Tenant isolation — SOLID for several bounded workflows; overall IN PROGRESS

**Positive source/test evidence**
- Membership access is re-resolved from current user, tenant, membership, role and permission rows rather than trusting permissions embedded in JWT.
- The central inventory posting service tenant-scopes references, locks affected stock records, validates balances/reservations/serial state and writes balance, ledger, serial and audit effects in one transaction.
- MySQL 8.4/Testcontainers suites cover important inbound, putaway, outbound, picking, packing, shipping, transfer, stock-count, replenishment, inventory and reporting tenant boundaries, including foreign serials, nested parent/child IDs, bulk mixed-tenant inputs, no-side-effect assertions and selected concurrency races.
- PR #537 adds MySQL A/B coverage for inventory position and all seven workflow-status aggregates in operational reporting.
- PR #536 merges authenticated C1 HTTP boundary evidence for picking, putaway, shipping and adjustment command routes. These tests are adapter-level evidence; they do not replace MySQL tenant-query evidence.

**Remaining verification**
- The complete effective route → controller → service → SQL → persistence matrix is not certified.
- Async worker and command-runner actor/tenant propagation still needs an explicit inventory and test boundary.
- New or changed query shapes and parent/child/bulk-ID paths must be added to the matrix only when source inspection finds a real uncovered path.

**Conclusion:** do not infer that every one of the 145 source mapping annotations has complete runtime and tenant-isolation evidence.

### P0.3 Support grant enforcement — PARTIAL, one consumer implemented

The support-grant lifecycle includes request/approval/rejection/revocation, time limits, current permission evaluation, exact tenant/scope checks, recent-MFA checks and transactional audit. The production consumer is deliberately narrow: `TENANT_METADATA_READ`. The scoped metadata route uses the grant rather than introducing general impersonation or proxy access. Do not expose additional scopes without a dedicated least-privilege consumer and expiry/revocation race evidence.

### P0.4 Platform Administrator provisioning — GAP

**Foundations present**
- Platform operator credential-authentication service and login-throttle persistence adapter.
- Platform JWT issuance/validation and trust-domain separation.
- Platform TOTP verifier, MFA secret encryption/key-ring primitives and replay-watermark schema.
- Platform Owner bootstrap-token cryptography and bootstrap-state schema.
- Six internal platform role definitions and role-administration logic.

**Missing production composition**
- No platform login HTTP controller or complete Spring-wired credential → MFA → JWT login flow was found. The existing `WmsPlatformBootstrapService` provisions the initial WMS tenant owner on a fresh database; it is not a Platform Owner/operator bootstrap. `WmsTenantProvisioningCommandRunner` provisions WMS tenants through a guarded command path; it is not a platform tenant-create HTTP endpoint.
- No complete operator enrollment/recovery/MFA activation lifecycle was found.
- The Platform Owner bootstrap-token service was not found connected to the V34 bootstrap-state table, encrypted delivery or an HTTP/command enrollment flow.
- The V35 replay-watermark schema was not found connected to a platform MFA persistence/orchestration service.
- No first Platform Owner has been provisioned by this repository audit.

The V37 login-throttle adapter is a persistence foundation; it does not complete login. Keep platform JWT, throttle and bootstrap disabled until the complete flow and deployment policy are reviewed.

### P0.5 Platform HTTP API — PARTIAL

The current `PlatformControlPlaneController` has 12 route methods for operator/tenant reads, operator role assignment/revocation, tenant lifecycle transitions, support-grant decisions and one scoped support metadata read. A separate platform security filter chain and persisted permission evaluator exist. High/critical platform permissions require recent MFA at the permission boundary.

Missing: platform login/bootstrap, operator create/invite/activation, tenant creation through the platform HTTP API, and a complete route-by-route positive/negative persisted-permission matrix. Tenant provisioning currently exists as a guarded command-runner/service path, not a platform tenant-create endpoint.

### Identity and membership lifecycle — SOLID (bounded)

The WMS global identity layer has production services for tenant invitations, invitation acceptance for new/existing users, email verification, password reset and authenticated password change. Tokens are purpose-bound digests with expiry and one-time consumption; invitation acceptance locks tenant then token and commits user/membership activation atomically; password changes increment credential version and revoke outstanding reset and tenant MFA reauthentication grants. Email payloads are encrypted before insertion into the outbox, and the worker uses leases/stale recovery with at-least-once delivery semantics.

Invitation acceptance deliberately does not auto-assign an operational role; a tenant administrator must grant an explicitly authorized role. This is least-privilege behavior, but the onboarding UI/API must make the next step clear. Email delivery still needs operational metrics, queue-age/lease alerting, dead-letter/replay controls and provider ambiguity runbook coverage. This identity lifecycle is separate from the missing tenant MFA HTTP/step-up flow described in P0.1.

## 4. Operational workflow and inventory evidence

| Area | Source/test assessment | Remaining gap or boundary |
|---|---|---|
| Inventory posting | **SOLID (bounded)** — central posting service owns on-hand/ledger/serial movement; transactional locking and MySQL regression evidence exist | C1 fresh-MFA proof is not enforced by this tenant action path |
| Inbound receiving | **PARTIAL** — tenant-scoped create/line/post and MySQL tests for accepted/rejected quantities and inventory effects | No complete cancel/reversal/edit lifecycle; business policy for follow-up partial receipt remains a decision |
| Putaway | **PARTIAL** — tenant-scoped task lifecycle, exact serial movement and MySQL tests | Source enforces READY → ASSIGNED → IN_PROGRESS; `start` and `confirm` require the assigned membership. Existing MySQL tests cover successful same-assignee execution but do not prove wrong-assignee denial/no-side-effect behavior. No cancel/reopen/reversal lifecycle. |
| Outbound allocation | **PARTIAL** — tenant-scoped allocation/reservation and workflow tests | `allocate` has no request/idempotency key; duplicate client retry can create additional allocation/reservation effects |
| Picking/packing/shipping | **SOLID (bounded)** — serial, package/session, tenant, parent/child and shipment state tests exist | Shipment cancellation/compensation and short-pick/partial-dispatch policy remain open |
| Reservation lifecycle | **GAP** — `WmsInventoryReservationService` exposes reserve/consume | No release/reversal operation for abandoned allocation/task/shipment paths; no shipment cancellation compensation |
| Inter-warehouse transfer | **SOLID (bounded)** — partial dispatch/receipt, GOOD/DAMAGED/SHORT reconciliation, exact serial handling and independent dispatcher/receiver controls | Cancellation/hold/variance compensation semantics remain a product decision |
| Stock count | **SOLID (bounded)** — MySQL suite covers snapshot/freeze/cancel, recount, serial identity, four-eyes approval, variance posting, concurrency and tenant boundaries | Does not close post-posting adjustment reversal or every HTTP permission/error path |
| Inventory adjustment | **SOLID (bounded)** — manual and count-linked adjustment paths have MySQL evidence for baseline freshness, reserved stock, rollback, tenant boundaries and SoD | Current policy is creator ≠ approver and creator ≠ poster; approver may also post. Three-person SoD is a product/security decision, not an existing defect. No post-posting reversal path was found |
| Replenishment | **PARTIAL** — MIN_MAX/MANUAL planning, task lifecycle, partial confirmation, reversal, cancellation and concurrency tests exist | `assign` sets status ASSIGNED, but `start`/`confirm` do not verify the current actor is the assigned membership. No wrong-assignee denial test was found. Decide whether assignment is a hard executor boundary or informational/supervisor-overridable. MIN_MAX threshold basis remains a business decision; planning is API-invoked, not scheduled |
| Reporting | **SOLID (bounded)** — read-only tenant operational summary, inventory position and seven workflow-status aggregates with MySQL A/B evidence | No broader report catalogue, date filters, exports, pagination or scheduled report delivery |

Additional confirmed scope gaps: putaway lacks an explicit wrong-assignee regression test despite source enforcement; replenishment assignment semantics are not enforced at start/confirm. The `business_partners` table is used by workflows, but no production partner CRUD application service/controller was found; the reporting package exposes only the operational summary, not a full analytics/report catalogue.

## 5. Priority 1 — API and temporal maturity

### Pagination and collection limits — PARTIAL
Some endpoints support page/size pagination (including platform reads, warehouse/location, inventory and item master-data paths). Many workflow list endpoints remain bare arrays with fixed `LIMIT 200` or `LIMIT 500`. This prevents unbounded reads but is not consistent client-driven pagination. Review endpoint by endpoint; preserve compatibility rather than applying a blanket rewrite.

### Error handling — PARTIAL / VERIFY
- WMS error advice provides stable safe envelopes for common 400/401/403/404/409/415 paths and a redacted generic 500 fallback.
- WMS advice does not explicitly map `HttpRequestMethodNotSupportedException`; the generic `Exception` handler can turn an unsupported method into a 500 instead of 405.
- Platform advice has explicit 405/400/403/404/409 mappings and correlation IDs. When both tenant WMS JWT and platform JWT configurations are enabled, the higher-precedence WMS advice also covers the WMS package and may intercept platform controller exceptions before the platform-specific advice. Add a full Spring Boot integration test with both chains enabled before claiming the platform error contract is effective in that deployment mode.
- Current tests cover representative error contracts, but the dual-advice/dual-security configuration is not certified end-to-end.

### OpenAPI — GAP
The build does not include a runtime OpenAPI generator such as springdoc. The DAST OpenAPI YAML is a scan input, not a generated, complete contract for all 21 controllers. API v1 request/response/permission/error documentation and generated/reviewed OpenAPI remain open.

### Timezone and scheduling — PARTIAL
- Tenant timezone is validated as an IANA zone; tenant business-date logic uses the tenant timezone and injected UTC clock.
- Several schedule fields remain timezone-free `LocalDateTime` values (inbound expected time, outbound/transfer scheduled time, putaway planned time). Tenant-local wall-clock, DST gap/overlap and UTC wire/storage semantics are not fully specified. The task-number helper uses tenant timezone, while warehouses also store their own timezone; whether task numbering/scheduling should follow tenant or warehouse timezone remains a product contract decision.
- The replenishment MIN_MAX planner is invoked through the API; it is not a scheduled background planning worker. Changing tenant timezone is currently possible while scheduled fields remain timezone-free, so the contract must define whether existing schedule values are UTC instants or tenant-local wall-clock values. The email outbox is the only production `@Scheduled` worker found in this source inventory. PR #539 prevents an immediate retry when SMTP accepts a message but the durable SENT transition fails; the worker leaves the lease for stale recovery. Because SMTP acceptance and the DB transition are not atomic, stale recovery can still resend and delivery remains at-least-once, not exactly-once. Worker metrics, queue-age/DLQ alerting, drain policy and operator runbooks remain open.

### API idempotency — PARTIAL
Request-ID behavior differs by command. Inventory posting and several workflow confirmations use request IDs, but a unique ID or conflict response is not automatically replay-safe idempotency. Outbound allocation currently has no request ID. Complete the mutation-by-mutation payload binding, retry, conflict and concurrency contract.

## 6. Tests, CI and runtime configuration

- Mainline test source contains 170 Java test files. Selected MySQL/Testcontainers suites provide stronger persistence evidence than mocked controller tests; HTTP tests prove only the adapter behavior they explicitly exercise.
- PR #544 merged `@Tag("adversarial")` on the Argon2 benchmark/concurrency tests and raised Backend CI timeout from 25 to 60 minutes.
- The Argon2 probes remain guarded by system properties `wms.argon2.benchmark=true` and `wms.argon2.concurrency=true`; ordinary CI does not execute those opt-in probes unless those properties are supplied.
- Mainline [Backend CI](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648865) passed 822 tests with 0 failures, 0 errors and 2 skips; the two skips are exactly `WmsArgon2idBenchmarkTest` and `WmsArgon2idConcurrencyTest`, each gated by its opt-in system property. The same job completed full regression/package, runtime entry-point verification and Docker image build. [CodeQL](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648717) and [dependency submission](https://github.com/Youuzzi/ZiroLogistics-Backend/actions/runs/47509648641) also passed. PR #544 authenticated DAST passed on its PR head.
- `pom.xml` configures JaCoCo reporting but no minimum coverage check was found. No springdoc OpenAPI or Spring Boot Actuator dependency was found in the inspected build.
- Runtime profile is `wms`; Java 21, Spring Boot 4.2.0, Spring Framework 7.1.0, MySQL 8.4 and Flyway V1–V37 are the current repository baseline. New migrations begin at V38.

## 7. Mainline changes relevant to this checkpoint

- [PR #536](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/536) merged the authenticated C1 HTTP boundary follow-up and master gap register. [PR #530](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/530) was closed without merge; its branch is not mainline evidence.
- [PR #537](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/537) merged MySQL A/B tenant isolation coverage for the reporting inventory-position query and all seven workflow aggregates.
- [PR #544](https://github.com/Youuzzi/ZiroLogistics-Backend/pull/544) merged the Argon2 adversarial test tags and 60-minute Backend CI timeout.

## 8. Audit limitations and next steps

This report records source-backed implementation boundaries and concrete evidence. It does not certify deployed secrets, production MySQL state, external monitoring, all runtime route registrations, or every possible data/concurrency combination. The full route-to-query matrix, complete privileged permission matrix, temporal API contract, OpenAPI generation and worker operational controls remain open.

Next sequence:
1. Complete the remaining file-level route/query and authorization review; attach exact source/test evidence to each route family.
2. Close P0.1 tenant MFA orchestration and C1 transactional enforcement.
3. Complete P0.4 platform operator bootstrap/login/MFA and P0.5 platform tenant/operator lifecycle API.
4. Design reservation release and shipment/receiving/putaway cancellation compensation before implementing ledger changes.
5. Close P1 error, pagination, OpenAPI and temporal contracts with integration tests.
6. Keep all docs aligned with the exact merged main commit; do not claim completion from docs or test names alone.


## 8. Post-baseline execution addendum — 2026-12-05

The inventory and deep-review sections above remain anchored to main commit `02f3f73523d960c1cf781d82b9873140d627241c`; they are not silently re-baselined by later PRs. Subsequent execution closed two mapped findings:

- PR #546 (`c9bec88284c3eedb2b69750d73d8e753305a3b44`) closes CAP007-F04 by enforcing the authenticated assigned membership in replenishment `start` and `confirm`, with MySQL negative-path assertions for unchanged confirmation and stock state.
- PR #547 (`d5809a8d7531ba21f9a3a15572c1659cc013e479`) closes CAP005-F04 by proving existing putaway assignee checks reject a second active same-tenant membership, with unchanged task, confirmation, ledger and inventory state.
- PR #548 is a follow-up WMS HTTP error-contract fix for unsupported methods; it remains pending required CI at this update. The separate dual-security-chain advice-precedence question remains open.

These changes do not complete the repository-wide review: all 231 production Java and 170 test Java files have not yet received documented file-by-file review.


### Error advice precedence follow-up (PR #549)

Source review of `WmsAuthenticationExceptionHandler` and `PlatformControlPlaneExceptionHandler` found that the WMS advice scans the broad `com.zirocraft.zirologistics.wms` package, including `platform`, and its generic `Exception` handler had highest precedence. That could mask the platform-specific correlation-ID error envelope. PR #549 assigns highest precedence to the platform controller-specific advice and lowest precedence to the broad WMS advice, with a combined-advice MockMvc regression test asserting that platform exceptions retain `correlationId`. This focused advice-resolution test is not a substitute for a full Spring Boot context with both JWT security chains enabled.
