# Central Platform Migration Roadmap

**Status:** DOCUMENTED ONLY — phased target plan  
**Date:** 2026-11-30

## Principles

- Keep POS, WMS, CMS and future products independently deployable and operational.
- Centralize internal operator identity and global governance, not customer identity or product business data.
- Do not directly share product databases.
- Do not replace existing product authentication or move identities until an explicit migration decision is approved.
- WMS Stage 16 remains the immediate WMS implementation priority.

## Phase 0 — Product security readiness (current)

**Status: PARTIAL / in progress**

- Complete WMS Stage 16 security and QA gates.
- Maintain separate tenant and platform trust domains.
- Reconcile source/documentation drift in WMS.
- Preserve WMS-local platform foundations as transitional.
- Audit POS and CMS separately before promising compatibility.

Exit: exact-head CI green, security gates closed, current implementation evidence and runbooks available.

## Phase 1 — Canonical Central Platform contracts

**Status: DOCUMENTED ONLY**

- Approve six shared platform roles and canonical permission catalogue.
- Define role-to-permission policy, delegation and dual-control requirements.
- Define Central Identity OIDC issuer, MFA, recovery, session revocation and key rotation.
- Define product registry, tenant mapping, support grants, billing boundaries and audit event envelope.
- Version product adapter API and token audiences.

Exit: reviewed architecture, threat model, API contracts, data classification and operational ownership.

## Phase 2 — Central Identity foundation

**Status: NOT IMPLEMENTED**

- Build internal operator directory and OIDC/OAuth2 authorization server.
- Implement password/credential lifecycle, MFA enrollment/verification, recovery, step-up and revocation.
- Implement operator lifecycle, abuse throttling, key management and authentication audit.
- Keep internal operator identity separate from product customer accounts.

Exit: security review, independent test suite, disaster recovery and controlled non-production deployment.

## Phase 3 — Central Platform governance service and console

**Status: NOT IMPLEMENTED**

- Implement canonical six-role policy and granular permissions.
- Implement operator role governance, segregation of duties, high-risk approvals and emergency controls.
- Implement product registry, tenant lifecycle orchestration, subscription/billing governance and global audit.
- Build central console using Central Identity; no direct product DB connectivity.

Exit: authorization and audit controls verified, operator lifecycle tested, break-glass process rehearsed.

## Phase 4 — WMS adapter compatibility

**Status: DOCUMENTED ONLY**

- Design WMS product-owned management API/adapter.
- Map central product/tenant references to WMS-local tenant IDs without replacing WMS tenant identity.
- Expose minimal metadata, lifecycle and health operations.
- Verify audience-specific service authentication, local authorization, idempotency, audit and degraded-mode behavior.
- Migrate WMS-local platform operator/global governance responsibilities only after explicit approval and tested rollback.

Exit: non-production contract tests and migration rehearsal; no direct Central Platform DB access.

## Phase 5 — POS and CMS adapters

**Status: NOT STARTED — repository audits required**

- Audit POS authentication, tenant membership, roles, permissions, security and current admin APIs.
- Audit CMS SaaS identity/tenant/site roles and distinguish official website publishing users.
- Define product-specific adapters and local enforcement.
- Do not import WMS code, database or tenant role definitions.

Exit: separate product security review and adapter conformance CI per repository.

## Phase 6 — Controlled rollout and operations

**Status: NOT IMPLEMENTED**

- Gradual operator migration with identity reconciliation and explicit user confirmation.
- Dual-run/compatibility window and rollback plan.
- Key rotation, monitoring, alerting, incident response and disaster recovery.
- Audit reconciliation, support-grant review and periodic access recertification.
- Retire WMS-local global governance only after Central Platform is authoritative and products remain independently operational.

## Approval gates

Explicit approval is required before production deployment, operator identity migration, auth replacement, destructive migrations, global role-policy changes, cross-product behavior changes or any action that could disrupt active product milestones.
