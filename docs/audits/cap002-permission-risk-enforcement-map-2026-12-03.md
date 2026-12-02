# CAP-002 — Permission Risk Metadata and Action-Boundary Enforcement Map

**Checkpoint:** 2026-12-03, current `main` after PR #514.
**Status:** Source-search and existing-evidence reconciliation; not a security certification.
**Scope:** Tenant WMS permission-risk metadata, action-time MFA, audit obligations, and separation-of-duties enforcement.
**Non-goals:** No runtime policy change, permission grant expansion, role-template change, MFA bypass, bootstrap, or production configuration change.

## 1. Executive finding

The tenant WMS permission model has a useful, immutable 94-entry risk registry. It classifies each permission by module, risk class (G1/M1/R1/O1/C1/A1), tenant assignability, fresh-MFA requirement, audit requirement, and optional separation-of-duties group. The registry is aligned with the persisted permission catalogue by existing MySQL integration evidence.

**The registry is classification metadata, not an action authorization engine.** A targeted search of current `main` for `WmsTenantPermissionRiskRegistry.require`, `WmsTenantPermissionRiskRegistry.find`, `freshMfaRequired`, and `separationOfDutiesGroup` found the registry definition, documentation, and registry tests, but no production action-service consumer of those metadata accessors. This is a bounded code-search result and must be followed by a full source call-site review before making an absolute absence claim.

The immediate gap is therefore not “missing RBAC.” Exact persisted permission checks and selected workflow-specific controls exist. The gap is that metadata obligations are not demonstrably consumed as a common action-time policy across every protected command.

## 2. Evidence reviewed

- `WmsTenantPermissionRiskRegistry`: 94 explicit permission entries and immutable lookup/collection API.
- `WmsTenantPermissionRiskRegistryTest`: classification invariants, critical workflow groups, unknown-code rejection, immutable collections.
- `WmsTenantPermissionRiskRegistryMySqlIntegrationTest`: registry-to-persisted-catalogue parity.
- `WmsTenantPermissionPolicy`: Owner baseline, catalogue visibility, custom-role delegation, protected self-assignment roles, and 13 immutable operational role templates.
- `WmsRoleManagementService`: custom-role grants require both the delegable allowlist and the acting membership's current effective permissions.
- `separation-of-duties-current-state-audit.md`: existing persisted actor comparisons and known workflow-specific gaps/decisions.
- `tenant-role-permission-current-state.md`, `tenant-rbac-permission-catalogue-audit.md`, and `permission-risk-registry.md`: current policy and metadata boundaries.

## 3. Risk metadata is not runtime enforcement

| Metadata field | Registry meaning | Required runtime proof |
|---|---|---|
| `riskClass` | Classifies permission impact | Action authorization still requires the exact persisted permission; risk class must not be treated as a grant |
| `tenantAssignable` | Whether a tenant custom role may receive a permission | Grant-time policy must use the canonical policy; catalogue visibility is not grantability |
| `freshMfaRequired` | Marks actions intended to require fresh MFA | The protected service must validate a persisted, unexpired, action-bound MFA proof before mutation |
| `auditRequired` | Marks mutations/critical actions requiring audit | The same transaction must persist actor, action, target and outcome evidence; audit failure must roll back protected mutation |
| `separationOfDutiesGroup` | Names a workflow conflict group | Domain service must compare persisted actors at the correct transaction/line/command scope |

Current source evidence confirms the registry is immutable and catalogue-consistent. It does not establish universal action-time MFA, automatic audit enforcement, or generic SoD enforcement.

## 4. Existing SoD enforcement evidence

| Workflow | Existing source/test evidence | Remaining boundary |
|---|---|---|
| Inbound receipt | Receipt creator is compared with posting membership; MySQL denial test asserts unchanged DRAFT state before independent poster succeeds | Confirm identity comparison policy (membership vs human user) and all posting entry points |
| Outbound shipping | Shipment creator is compared with final shipping membership; MySQL denial test asserts unchanged PACKED state and ledger count | Confirm all ship routes and identity comparison policy |
| Inter-warehouse transfer | Receiver guard checks every membership that dispatched partial quantities; MySQL test covers multiple dispatch actors | Confirm direct service paths and full actor history under all partial/retry paths |
| Stock count | Counter/reviewer/approver actor relationships are checked at line/header scope; MySQL tests cover self-review and four-eyes approval | Revalidate every recount and line mutation path |
| Inventory adjustment | Creator cannot approve or post own adjustment; creator identity is persisted | Approver-versus-poster relationship is not enforced in inspected service and requires explicit product/risk decision |
| Replenishment reversal | Registry marks reversal A1 and names `REPLENISHMENT_REVERSAL` | Verify persisted confirmation actor and whether reversal requires a distinct actor; do not infer from one-time reversal/idempotency tests |

The six named registry SoD groups are: `INBOUND_RECEIPT`, `OUTBOUND_SHIPMENT`, `INTER_WAREHOUSE_TRANSFER`, `STOCK_COUNT`, `INVENTORY_ADJUSTMENT`, and `REPLENISHMENT_REVERSAL`.

C1 permissions without a named group (for example direct inventory posting, reservation, allocation, picking confirmation, putaway confirmation and replenishment confirmation) need threat-model classification. A missing group is not proof that no control is required, and a C1 classification does not automatically mean a second actor is required.

## 5. CAP-002 gap register

| ID | Finding | Priority | Status / next evidence |
|---|---|---:|---|
| CAP002-RISK-01 | 94-entry registry is not demonstrably consumed by production action services | P0 | Open; enumerate every protected command and determine explicit metadata policy consumption |
| CAP002-RISK-02 | Fresh-MFA metadata has no demonstrated universal tenant action-time enforcement | P0 | Open; trace tenant MFA proof persistence, freshness, binding, replay prevention and privileged service use |
| CAP002-RISK-03 | Audit-required metadata is not demonstrated as a universal interceptor/policy | P0 | Partial; map every mutation to transactional audit writes and failure rollback |
| CAP002-RISK-04 | Named SoD groups are not automatically enforced by the registry | P0 | Partial; map each group to exact service guard, persisted actor columns, test and partial-operation semantics |
| CAP002-RISK-05 | Adjustment approver-versus-poster policy is unresolved | P1 | Decision required; do not add a restriction without product approval |
| CAP002-RISK-06 | Replenishment reversal actor rule is not established by current evidence | P1 | Open; inspect confirmation actor persistence and service guard |
| CAP002-RISK-07 | C1 permissions without named SoD groups lack a recorded threat-model disposition | P1 | Open; classify as independent actor, same-actor permitted, or other compensating control |
| CAP002-RISK-08 | Membership-ID versus user-ID comparison semantics are not consistently stated as a policy | P1 | Decision required; define human identity semantics for multi-membership users |
| CAP002-RISK-09 | Full permission-to-controller-to-service-to-query-to-test crosswalk is not complete | P0 | Open; produce generated or source-backed matrix and close missing route-level evidence |

## 6. Safe implementation sequence

1. Complete a source call-site inventory for all 94 permission codes and every protected service command. Record exact permission check, risk metadata, actor fields, audit write, tenant predicate, and test reference.
2. Decide whether tenant MFA is mandatory for selected C1/A1 actions. If yes, define proof freshness, action binding, reauthentication, replay prevention, recovery behavior and fail-closed behavior before code changes.
3. Define a small immutable action-policy abstraction only after the source crosswalk and product/security decisions are approved. Do not add a generic aspect/interceptor that assumes all services have the same actor or transaction semantics.
4. Preserve workflow-owned SoD checks where they are correct. Extend only concrete gaps with MySQL tests proving denial and zero stock/state/audit side effects.
5. Treat audit as part of the protected transaction. Verify audit failure rolls back permission/role/workflow mutations.
6. Keep custom-role delegation, Tenant Owner grants, 13 operational templates and the 94-entry risk classification unchanged until separately reviewed.
7. Update the capability register only after each bounded finding has source, test, PR and merged-main evidence.

## 7. Explicit non-claims

This audit does not claim that all WMS permissions are incorrectly authorized, that every C1 action requires a second actor, or that all existing workflow SoD controls are absent. It does not certify universal tenant MFA, audit, SoD, route-to-query isolation, or production readiness. It does not authorize changing roles, grants, MFA settings, bootstrap state, or production secrets.

**Disposition:** CAP-002 remains IN PROGRESS. The next technical deliverable is the full permission/action crosswalk; the next implementation deliverable must be selected from a concrete P0 finding after that crosswalk is complete.
