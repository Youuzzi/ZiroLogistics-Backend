# CAP-002 — C1 High-Risk Action Method Traces

**Date:** 2026-12-03
**Status (reconciled 2026-12-04):** IN PROGRESS — C1 action families remain without action-time fresh-MFA enforcement. PRs #520, #522–#527 add reservation/SoD and step-up purpose/schema foundations; #524 adds tenant TOTP enrollment foundations; #532/#533 add narrow authenticated HTTP denial/forwarding evidence. The follow-up branch for PR #530's remaining picking, putaway, shipping-commit and adjustment HTTP cases is being revalidated against post-#535 mainline.
**Baseline:** `main` after PR #525 (`aaff6c2f`).
**Scope:** Source-backed method-level trace for direct inventory posting, outbound allocation/reservation, picking confirmation, putaway confirmation, and replenishment confirmation. This is a bounded review, not a complete authorization certification.

## 1. Executive findings

Five C1 permissions in the registry are marked `freshMfaRequired=true`, `auditRequired=true`, and have no named SoD group:

- `WMS_INVENTORY_POST`
- `WMS_INVENTORY_RESERVE`
- `WMS_OUTBOUND_SHIPMENT_ALLOCATE`
- `WMS_PICKING_CONFIRM`
- `WMS_PUTAWAY_CONFIRM`
- `WMS_REPLENISHMENT_TASK_CONFIRM`

The six codes above are all classified as C1 in `WmsTenantPermissionRiskRegistry`. The reviewed service paths do enforce operation-specific persisted permissions and write transactional audit evidence. However, the reviewed action methods do not invoke a fresh-MFA verifier or consume the risk-registry metadata. This is consistent with the bounded registry-consumer search recorded in the CAP-002 risk map; it is not a claim that no MFA logic exists anywhere in the repository.

A further authorization contract is implicit in the service call graph: outbound allocation requires both `WMS_OUTBOUND_SHIPMENT_ALLOCATE` and `WMS_INVENTORY_RESERVE`; picking confirmation requires both `WMS_PICKING_CONFIRM` and `WMS_INVENTORY_RESERVE`, because picking calls the reservation service's `consume` method and that method uses the same permission gate as `reserve`. The current `SYS_OUTBOUND_OPERATOR` role template grants all of these permissions, so this is not currently a demonstrated role-template outage. It is an implicit service dependency that must be documented and tested explicitly.

## 2. Method-level traces

### 2.1 Direct inventory posting — `WMS_INVENTORY_POST`

- **HTTP:** `POST /api/wms/v1/tenants/current/inventory/postings`
- **Controller:** `WmsInventoryController.post` forwards the authenticated `WmsAuthenticatedPrincipal` and request command.
- **Service:** `WmsInventoryPostingService.post` delegates to `postInternal(..., "WMS_INVENTORY_POST")`.
- **Authorization:** `postInternal` resolves the live membership and checks the exact required permission. Tenant lock is acquired before permission resolution to serialize role/membership changes against posting.
- **Persistence:** tenant-scoped warehouse/location/item/lot/serial resolution and locking; balance updates; immutable inventory-ledger inserts; serial transitions; `tenant_audit_events` write.
- **Transaction:** `@Transactional`; balance, ledger, serial and audit changes share the transaction.
- **Evidence:** `WmsInventoryPostingMySqlIntegrationTest.postsActualQuantitiesAndRejectsDuplicateRequestWithoutDoublePosting`, `auditFailureAfterInventoryLedgerWritesRollsBackTheEntirePosting`, `inventoryPostingWaitsForConcurrentPermissionRevocationBeforeResolvingAccess`, and cross-tenant reference denial tests.
- **Gap:** the method checks `WMS_INVENTORY_POST` but does not demonstrate the registry's `freshMfaRequired` requirement at action time. Existing service tests cover permission revocation and audit rollback, but not an MFA-present/MFA-absent action contract or authenticated HTTP permission matrix.

### 2.2 Outbound allocation — `WMS_OUTBOUND_SHIPMENT_ALLOCATE` + `WMS_INVENTORY_RESERVE`

- **HTTP:** `POST /api/wms/v1/tenants/current/outbound-shipments/{shipmentPublicId}/lines/{linePublicId}/allocations`
- **Controller:** `WmsOutboundShipmentController.allocate` forwards the principal and allocation command.
- **Service:** `WmsOutboundShipmentService.allocate` checks `WMS_OUTBOUND_SHIPMENT_ALLOCATE`, requires a DRAFT shipment, and resolves the line under the tenant-owned shipment.
- **Nested boundary:** for every allocation row it calls `WmsInventoryReservationService.reserve`, which independently checks `WMS_INVENTORY_RESERVE`.
- **Persistence:** reservation locks tenant, warehouse, location, item, optional lot, serials and balance bucket; increments `inventory_balances.reserved_qty`. The outer service writes outbound allocation rows, serial links, line allocated quantity, and an outbound audit event.
- **Transaction:** both service calls are transactional and participate in the outer allocation transaction; failures roll back reservation and shipment allocation together.
- **Evidence:** `WmsOutboundShipmentMySqlIntegrationTest.partialAllocationReservesStockAndReleaseRequiresFullAllocation`, `overAllocationRollsBackReservationAndAllocationRows`, `outboundAllocationRejectsForeignTenantNestedShipmentLineWithoutReservingStock`, `outboundAllocationRejectsMixedTenantBulkSerialIdsAtomically`, and `WmsInventoryPostingMySqlIntegrationTest` reservation concurrency/race cases.
- **Gap:** no identified test isolates the two permission gates (allocate present/reserve absent, and vice versa). The service contract currently requires both. The registry metadata marks both as fresh-MFA-required, but no action-time MFA check is shown in either method.

### 2.3 Picking confirmation — `WMS_PICKING_CONFIRM` + implicit `WMS_INVENTORY_RESERVE`

- **HTTP:** `POST /api/wms/v1/tenants/current/picking-tasks/{taskPublicId}/lines/{lineNumber}/confirm`
- **Controller:** `WmsPickingManagementController.confirm` forwards the principal and validated request.
- **Service:** `WmsPickingManagementService.confirm` checks `WMS_PICKING_CONFIRM`, verifies task state and assigned membership, locks the picking line and validates quantity, serial allocation and staging location.
- **Nested boundary:** it calls `WmsInventoryReservationService.consume`; the shared reservation access resolver also checks `WMS_INVENTORY_RESERVE`. It then calls `WmsInventoryPostingService.postFromWorkflow(..., "WMS_PICKING_CONFIRM")`, which restricts the workflow permission to TRANSFER movement and rechecks that exact permission.
- **Persistence:** picking confirmation, reserved quantity decrement, paired source/staging inventory posting, ledger, serial movement, picking task/line, outbound allocation/line/shipment progress, and audit evidence are updated inside the transaction.
- **Evidence:** `WmsOutboundShipmentMySqlIntegrationTest.pickingConsumesReservationAndMovesStockToStagingAtomically`, `pickingRejectsMixedTenantSerialIdsWithoutChangingPickingOrInventoryState`, `duplicatePickingAndPackingRequestIdsCannotRepeatWorkflowEffects`. The fixture role deliberately grants both `WMS_PICKING_CONFIRM` and `WMS_INVENTORY_RESERVE`.
- **Gap:** no negative test proves the intended permission contract when only one of those two permissions is present. This is an implicit dependency, not a demonstrated bypass. The action also lacks demonstrated fresh-MFA enforcement.

### 2.4 Putaway confirmation — `WMS_PUTAWAY_CONFIRM`

- **HTTP:** `POST /api/wms/v1/tenants/current/putaway-tasks/{taskPublicId}/lines/{linePublicId}/confirm`
- **Controller:** `WmsPutawayManagementController.confirm` forwards the principal and validated confirmation command.
- **Service:** `WmsPutawayManagementService.confirm` checks `WMS_PUTAWAY_CONFIRM`, validates assigned membership, task/line ownership, source receipt evidence, destination warehouse/location, serial selection and confirmation idempotency.
- **Nested boundary:** inventory movement is delegated to `WmsInventoryPostingService.postFromWorkflow(..., "WMS_PUTAWAY_CONFIRM")`, which allows TRANSFER movement for this permission and rechecks the exact persisted permission.
- **Persistence:** inventory balances/ledger/serial state, putaway confirmation, line/task quantities and status, and audit events are written in the transaction.
- **Evidence:** `WmsPutawayManagementMySqlIntegrationTest.partialConfirmationsMoveStockAndCompleteTaskOnlyAfterPlannedQuantityIsMoved`, `retryingTheSamePutawayRequestReturnsOriginalConfirmationWithoutMovingStockAgain`, `overConfirmationIsRejectedWithoutPostingAnyInventoryMovement`, `serialTrackedPutawayMovesOnlyTheSelectedReceiptSerial`, and foreign-tenant line denial.
- **Gap:** service-level workflow evidence exists, but no action-time fresh-MFA proof or complete authenticated HTTP permission-denial matrix was identified.

### 2.5 Replenishment confirmation — `WMS_REPLENISHMENT_TASK_CONFIRM`

- **HTTP:** `POST /api/wms/v1/tenants/current/replenishment-tasks/{taskPublicId}/confirm`
- **Controller:** `WmsReplenishmentTaskController.confirm` forwards the principal and validated command.
- **Service:** `WmsReplenishmentTaskService.confirm` checks `WMS_REPLENISHMENT_TASK_CONFIRM`, locks the active tenant, task and line, validates task state, remaining planned quantity and serial identity.
- **Nested boundary:** calls `WmsInventoryPostingService.postFromWorkflow(..., "WMS_REPLENISHMENT_TASK_CONFIRM")`, which permits TRANSFER movement for this exact workflow permission and rechecks it.
- **Persistence:** paired source/destination inventory posting, ledger/serial movement, confirmation record, task-line quantity/status, task status and tenant audit event are written in the transaction.
- **Evidence:** `WmsReplenishmentConcurrencyMySqlIntegrationTest.simultaneousConfirmationsFromDifferentTasksCannotOversellSharedSourceBucket`, `simultaneousConfirmationsAgainstSameLineCannotExceedPlannedQuantity`, `duplicateReplenishmentConfirmationRequestCannotMoveStockTwice`, plus tenant-isolation coverage.
- **Gap:** no action-time fresh-MFA proof. `WmsReplenishmentHttpBoundaryTest` has only unauthenticated list/detail rejection for task routes; authenticated mutation authorization/forwarding is not established by that boundary test.

## 3. Cross-cutting authorization observations

| Observation | Evidence | Classification |
|---|---|---|
| All six C1 permissions above have `freshMfaRequired=true`, `auditRequired=true`, and no named SoD group in the registry | `WmsTenantPermissionRiskRegistry` | Registry policy metadata |
| The reviewed service methods check persisted operation-specific permissions | Exact `access(..., permission)` calls and `postFromWorkflow` permission map | Enforced |
| The reviewed services write audit evidence for successful mutations; posting writes its own inventory audit | Service audit helpers and posting `writeAudit` | Enforced for the reviewed paths |
| No reviewed method demonstrates a fresh-MFA check or risk-registry metadata lookup | Bounded source inspection of the named action paths and prior metadata-consumer search | Confirmed bounded enforcement gap |
| Outbound allocation and picking confirmation depend on `WMS_INVENTORY_RESERVE` in addition to their own operation permission | `allocate → reserve`; `confirm → consume`; shared reservation resolver checks reserve | Implicit permission contract |
| System outbound operator grants allocate, reserve and picking-confirm together | `WmsTenantPermissionPolicy` and V28 reconciliation migration | Current system-role alignment; not proof of custom-role behavior |
| MySQL integration coverage is materially stronger than HTTP permission coverage for these workflows | Named test classes; replenishment HTTP boundary is anonymous-only for task list/detail | Verification gap |

## 4. Findings and next actions

| ID | Finding | Priority | Required next step |
|---|---|---|---|
| CAP002-C1-01 | Fresh MFA is declared for six C1 actions but not demonstrated at action time in the traced service paths | P0 | Define trusted MFA freshness evidence (issuer, factor, timestamp, max age, token binding) and fail-closed behavior before implementation |
| CAP002-C1-02 | Outbound allocation and picking confirmation rely on an implicit secondary `WMS_INVENTORY_RESERVE` gate | P1 | Decide whether this is intentional capability composition; codify the dependency and add isolated positive/negative tests |
| CAP002-C1-03 | C1 action audit evidence exists in the reviewed transactional workflows, but no central risk-metadata policy consumes `auditRequired` | P1 | Decide whether audit remains workflow-owned or becomes a shared policy contract; preserve atomic rollback |
| CAP002-C1-04 | C1 actions without a named SoD group have no documented threat-model disposition yet | P1 | Decide per action whether it is a commitment step requiring independent actor separation or an execution step protected by workflow controls |
| CAP002-C1-05 | Authenticated HTTP forwarding/403 evidence is merged for replenishment (#525), direct inventory posting and outbound allocation (#533), plus reporting denial (#532); picking, putaway, shipping commit and adjustment evidence is in open PR #530, whose Backend CI was cancelled before full regression/package | P1 | Synchronize #530 with current main, rerun required checks, then complete remaining route-family coverage while retaining persisted-permission service/MySQL evidence |
| CAP002-C1-06 | Generic direct posting can perform broad inventory movements without a workflow document if `WMS_INVENTORY_POST` is granted; canonical role policy currently keeps the permission unassigned | P0 | Preserve the no-grant boundary; explicitly threat-model and test every allowed direct movement before any future grant or template change |

## 5. Guardrails

- No source code, role template, permission grant, MFA setting, SoD rule, schema, migration, bootstrap account, database or secret is changed by this audit.
- Do not infer that every C1 permission must require a different actor; decide from the workflow threat model.
- Do not remove the `WMS_INVENTORY_RESERVE` check or alter role grants until the intended permission composition is approved and tests establish the desired least-privilege contract.
- Do not implement MFA by trusting a client-supplied boolean or request field. The proof must be server-verifiable and bound to the authenticated principal/session.
- CAP-002 remains IN PROGRESS.

## 6. Tenant MFA prerequisite — orchestration is not ready

The separate tenant MFA contract and current principal source materially constrain remediation:

- `WmsAuthenticatedPrincipal` contains user, tenant, membership, credential version and permission codes; it carries no authoritative step-up proof or MFA assurance.
- The ordinary tenant access token does not provide authoritative MFA assurance. Do not treat a client-supplied flag or a copied platform MFA claim as tenant proof.
- Factor lifecycle, replay protection, recovery-code persistence and password-reauthentication grant storage have implementation foundations. PR #524 now implements application-level enrollment start, TOTP confirmation, durable failure throttling, and one-time recovery-code issuance. Recovery redemption/revocation orchestration, step-up challenge/proof verification, transactional proof consumption and tenant MFA HTTP integration remain incomplete. MFA is disabled by default.
- The platform operator MFA evaluator is a separate trust domain and cannot be reused as tenant-user assurance.


- V36 and the updated `MySqlWmsTenantMfaStepUpProofStorageAdapter` now accept the five server-defined C1 action purposes: `WMS_INVENTORY_POST`, `WMS_OUTBOUND_SHIPMENT_ALLOCATE`, `WMS_PICKING_CONFIRM`, `WMS_PUTAWAY_CONFIRM`, and `WMS_REPLENISHMENT_TASK_CONFIRM`. This is purpose/schema readiness only; it does not create challenges, verify TOTP, issue proofs, or enforce proof consumption.


- **Direct-posting grant boundary:** `WMS_INVENTORY_POST` is not tenant-assignable, is excluded from the Tenant Owner template, and was not found in any of the 13 canonical system-role templates in `WmsTenantPermissionPolicy`. The direct `POST /inventory/postings` API is therefore not granted by the current canonical role model. This restriction is important: if explicitly granted, the generic API accepts a broad movement set (`RECEIPT`, `ISSUE`, intra-warehouse `TRANSFER`, `RETURN`, `DAMAGE`, `STATUS_CHANGE`, and `OPENING_BALANCE`) without requiring the corresponding inbound, outbound-shipping, return, or putaway business document. Structural validation and atomic ledger/audit writes do not replace workflow authorization or SoD. Keep this permission unavailable to ordinary operational templates unless a separately reviewed use case, step-up proof and compensating controls are approved.

Therefore CAP002-C1-01 has two ordered dependencies: first complete tenant MFA orchestration and proof lifecycle; then consume the server-verifiable, purpose-bound, single-use proof inside each protected action transaction. Do not implement a placeholder boolean, JWT-only timestamp, or direct platform evaluator reuse. See `docs/security/tenant-mfa-and-step-up-authentication-contract.md` and the P0 tenant-MFA item in `docs/roadmap/backend-improvement-roadmap.md`.


## 7. Isolated reservation permission contract — PR #520

PR #520 is merged and its MySQL 8.4 integration scenarios are part of `main`. They verify the implicit permission dependency identified above.

- Outbound allocation with `WMS_OUTBOUND_SHIPMENT_ALLOCATE` retained but `WMS_INVENTORY_RESERVE` removed must be denied by the nested reservation boundary. The test asserts that reserved stock and outbound allocation rows remain unchanged.
- Outbound allocation with `WMS_INVENTORY_RESERVE` retained but `WMS_OUTBOUND_SHIPMENT_ALLOCATE` removed must be denied by the shipment boundary. The test asserts that no reservation or allocation is created.
- Picking confirmation with `WMS_PICKING_CONFIRM` retained but `WMS_INVENTORY_RESERVE` removed must be denied by the nested reservation-consumption boundary. The test asserts reserved/on-hand quantities, ledger row count, and picked quantity remain unchanged.
- Picking confirmation with `WMS_INVENTORY_RESERVE` retained but `WMS_PICKING_CONFIRM` removed must be denied by the picking service boundary, with reserved/on-hand quantities, ledger count, and picked quantity unchanged. Added in the 2026-12-06 continued audit as `pickingConfirmationRequiresPickingPermissionEvenWhenInventoryReserveIsGranted`.
- The test fixture creates a tenant custom role (`is_system_role = 0`) and grants the operation permissions for positive-path scenarios, so these present/absent combinations are checked against a custom permission set as well as the system role template definition.

PR #520 merged the original allocation/reservation and reserve/picking negative checks. The 2026-12-06 continued audit adds the missing `WMS_PICKING_CONFIRM` absent / `WMS_INVENTORY_RESERVE` present negative check. The outbound MySQL integration class then passed 32 tests with 0 failures/errors/skips. The current local evidence covers all independent permission-denial combinations and positive workflows on a tenant custom role. CAP002-F05 remains IN PROGRESS until this follow-up test and documentation update are merged under the register's closure rule. This evidence does not implement fresh-MFA enforcement, change the permission catalogue, or decide whether the permissions should remain coupled; both are currently required.


## 8. Replenishment reversal SoD disposition — verified on main source (2026-12-03)

The earlier open question for `REPLENISHMENT_REVERSAL` is resolved by the current service and MySQL evidence. `WmsReplenishmentTaskService.reverse` loads the original confirmation's persisted confirming membership and user, then rejects the action if either identifier matches the current actor. The rejection precedes the inventory posting call and all reversal persistence. The MySQL scenario `taskLifecycleSupportsPartialConfirmationAndOneTimeAtomicReversal` verifies self-reversal denial without ledger, reversal-row, or reversal-audit changes; independent-user reversal success with exactly one task audit event; and duplicate reversal rejection. The serial scenario verifies the same independent-actor rule while restoring the exact serial identity.

This closes only the replenishment-reversal SoD classification/evidence item. It does not close CAP-002's fresh-MFA gap, does not prove universal audit metadata consumption, and does not justify adding a blanket SoD group to every C1 execution permission. Direct inventory posting remains a separately controlled permission and is not made assignable by this disposition.


## Replenishment HTTP authentication evidence

The replenishment HTTP boundary suite retains unauthenticated 401 checks and adds authenticated bearer-token cases for the task-list route. The cases use the resource-server filter chain with a mocked JWT decoder and converter that produce a complete WmsAuthenticatedPrincipal.

- An authenticated request reaches WmsReplenishmentTaskService.list with the exact resolved principal.
- When the application service raises AccessDeniedException, the WMS HTTP exception boundary returns 403.
- A service-level negative test resolves the current membership with no effective permissions and proves WmsReplenishmentTaskService.list raises AccessDeniedException before any tenant data query.

These tests separately establish bearer authentication/principal forwarding, HTTP denial mapping, and the actual service permission gate. They do not claim that a mocked service proves its own permission enforcement.


## Replenishment mutation HTTP matrix — PR #525

PR #525 is merged to `main` and extends the existing authenticated HTTP boundary suite across all seven task mutation/reversal routes:

- Manual task creation
- Release
- Assignment
- Start
- Confirmation
- Cancellation
- Confirmation reversal

The matrix asserts three distinct boundary properties: anonymous requests receive 401 without invoking the application service; authenticated bearer requests forward the exact resolved `WmsAuthenticatedPrincipal` and mapped command arguments to the corresponding service method; and an application-layer `AccessDeniedException` maps to HTTP 403 for every mutation route.

This is HTTP adapter evidence only. Because the application service is mocked in this suite, it does not independently prove live permission resolution, tenant-scoped SQL, SoD, inventory rollback, or audit atomicity. Those remain covered by their dedicated service/MySQL tests and are not inferred from controller forwarding.

## 10. CAP-002 verification status after PR #524 and #525

- PR #524 (commit 05946e35) merges tenant TOTP enrollment orchestration. Backend CI, CodeQL and authenticated DAST passed on the PR commit; post-merge Backend CI and CodeQL also passed. MFA remains opt-in and disabled by default.
- PR #525 (commit aaff6c2f) merges the seven-route replenishment mutation/reversal HTTP boundary matrix. Backend CI, CodeQL and authenticated DAST passed on the final PR head (2bed387e).
- The #525 HTTP matrix verifies 401 for anonymous requests without service invocation, exact authenticated principal/command forwarding, and 403 mapping for application-layer permission denials. It does not itself prove the mocked service's permission logic.
- CAP002-C1-01 remains P0: enrollment is not step-up verification, and no C1 business action consumes a purpose-bound one-time proof inside its protected transaction.
- CAP002-C1-05 is partially closed: #525, #532 and #533 provide selected authenticated HTTP boundaries; #530 contains additional picking, putaway, shipping and adjustment coverage but is not merged and its Backend CI must be rerun after synchronization.


## 11. C1 step-up purpose foundation — PR #527 merged

The additive V36 migration expands the challenge and proof purpose constraints without rewriting V31 or V32. The application defines the same finite operational purpose set in `WmsTenantMfaStepUpPurpose`, and the proof persistence adapter accepts those purpose values. Integration coverage exercises each C1 purpose and continues to reject unsupported purpose strings.

`WMS_INVENTORY_RESERVE` is not a separate proof purpose because the reviewed call graph uses it as a nested permission gate during outbound allocation and picking confirmation. The outer workflow command will own the single purpose-bound proof, consumed once in the encompassing transaction. This avoids requiring multiple TOTP proofs for one business action while retaining the nested permission check.

This PR does **not** close CAP002-C1-01. Challenge creation, challenge attempt control, active-factor retrieval, TOTP verification with atomic replay protection, proof issuance, and proof consumption inside each protected business transaction remain open. No C1 service behavior or production MFA default changes in this slice.


## 12. C1 challenge persistence foundation — implementation in progress

A transaction-bound challenge storage port and MySQL adapter have been added against the V31 challenge table. The adapter stores only a SHA-256 digest, requires a caller transaction, validates the exact user/tenant/membership/credential-version/purpose binding, bounds challenge lifetime to two minutes, caps failed attempts at ten, and permits one successful consumption. The adapter is composed only behind the existing tenant-MFA opt-in configuration.

The MySQL 8.4 integration suite covers identity and purpose mismatch, expiry, future-created challenge rejection, attempt lockout, one-time consumption, rollback and transaction-mandatory behavior.

This is a persistence slice only. It does not yet retrieve the active factor, verify TOTP, advance the replay watermark, issue a proof, expose an HTTP endpoint, or enforce proof consumption in C1 business transactions. CAP002-C1-01 remains open and MFA remains disabled by default.


## 13. Additional authenticated HTTP boundary evidence — follow-up from PR #530

The follow-up test branch carries the four remaining C1 adapter cases into the post-#535 mainline:

- Picking confirmation: anonymous requests return 401 without service invocation; authenticated requests forward the resolved principal and mapped command; service permission denial maps to 403.
- Putaway confirmation: the same 401 / principal-and-command forwarding / 403 contract.
- Shipping commit: the same 401 / principal-and-command forwarding / 403 contract.
- Inventory-adjustment posting: the same 401 / principal forwarding / 403 contract.

The tests use mocked application services. They prove the HTTP authentication and adapter contract only; they do not prove persisted permission evaluation, tenant SQL isolation, SoD, inventory rollback, or audit atomicity. Those remain separate service/MySQL evidence requirements. Fresh-MFA action enforcement remains CAP002-F01 and is not closed by this HTTP coverage.

## 14. Outbound release tenant-isolation follow-up (2026-12-06)

`WmsOutboundShipmentMySqlIntegrationTest.outboundReleaseRejectsForeignTenantPrincipalWithoutChangingShipmentOrReservation` now verifies that a tenant-B principal cannot release a tenant-A shipment. The MySQL 8.4 Testcontainers case expects the tenant-scoped not-found response and asserts that shipment status stays DRAFT, reserved stock is unchanged, and no release audit event is inserted. The complete integration class passes 33/33 tests locally. This adds a specific route/service boundary proof; it does not close CAP002-F02's full route/query matrix.

## 15. Transfer receipt bulk-serial tenant-isolation follow-up (2026-12-06)

`WmsOutboundShipmentMySqlIntegrationTest.transferReceiptRejectsForeignTenantSerialWithoutChangingEitherTenant` dispatches a tenant-A serial transfer, then attempts to reconcile it using a tenant-B serial public ID. The service rejects the serial because it is not linked to that tenant-A allocation in `IN_TRANSIT` state. The test verifies no receipt ledger/audit, destination balance, allocation receipt quantity, transfer state, or serial state changes in either tenant. The service's current contract is `IllegalArgumentException` for a serial not linked to the allocation (rather than resource-not-found); the test follows that behavior. The complete MySQL 8.4 Testcontainers class passes 35/35 tests locally. CAP002-F02 remains in progress pending the full runtime route/query matrix.

The same class also contains `transferReceiptRejectsForeignTenantPrincipalWithoutChangingTransfer`. It attempts receipt against a tenant-A in-transit transfer with a tenant-B principal, expects tenant-scoped not-found, and verifies no allocation receipt, destination balance, inventory-ledger, transfer status, or audit changes. The later outbound class run passes 36/36 tests. CAP002-F02 remains in progress pending the full runtime route/query matrix.

## 16. Transfer dispatch bulk-serial tenant boundary (2026-12-06)

`WmsOutboundShipmentMySqlIntegrationTest.transferDispatchRejectsForeignTenantSerialWithoutStockOrLedgerSideEffects` attempts dispatch of a tenant-A transfer using a tenant-B serial ID. It expects the transfer allocation state check to reject the serial and verifies that both serials remain AVAILABLE, the transfer remains RELEASED, and neither tenant's ledger changes; tenant-A audit count also remains unchanged. The outbound MySQL 8.4 Testcontainers class passes 36/36 tests with the dispatch case included. CAP002-F02 remains in progress.

## 17. Transfer receipt child-allocation tenant boundary (2026-12-06)

`WmsOutboundShipmentMySqlIntegrationTest.transferReceiptRejectsForeignTenantAllocationWithoutChangingEitherTransfer` attempts to receive tenant A's in-transit transfer with tenant B's allocation public ID. The service returns tenant-scoped not-found; both transfers remain IN_TRANSIT, both destination balances and receipt counters stay unchanged, and ledger/audit counts for both tenants remain unchanged. The latest outbound MySQL 8.4 Testcontainers class passes 37/37 tests. CAP002-F02 remains in progress.

## 18. Final shipment ISSUE tenant boundary (2026-12-06)

Extended `packingRequiresPickedQuantitiesAndSealedPackagesBeforeShipmentBecomesPacked` through its existing packed-shipment phase: before the valid independent receiver ships the shipment, a different tenant's principal attempts the final ship. It receives tenant-scoped not-found; the shipment stays PACKED, tenant-A on-hand and ledger are unchanged, and tenant-B ledger/audit are unchanged. The independent authorized shipping path then continues and passes, preserving the positive workflow assertion. The complete outbound MySQL 8.4 Testcontainers class passes 37/37 tests. CAP002-F02 remains in progress.
