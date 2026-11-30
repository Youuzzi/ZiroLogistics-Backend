# ZiroCraft Central Platform Integration Architecture

**Status:** Architecture target and WMS source-backed compatibility assessment
**Document date:** 2026-11-30
**WMS source baseline:** `main` at `56f98bdf9e42a54e34561b4a418bcb51cdedee2a` (latest merged WMS source change in the audited mainline; subsequent #439 is documentation-only)
**Scope:** WMS repository only. POS, CMS, official website and other product repositories have not been audited by this document.

## 1. Executive architecture decision

ZiroCraft products remain independently deployable and independently operational:

- ZiroCraft POS owns its backend, database, customer identities, tenant/membership model, operational roles, permissions and outlet workflows.
- ZiroCraft WMS owns its backend, database, customer identities, tenant/membership model, operational roles, permissions and warehouse workflows.
- CMS SaaS owns its own customer/site identity, content model, authorization and runtime.
- The official ZiroCraft website content-management environment is a distinct website publishing concern. Website editors are not platform operators.
- Future products own their own data plane and product authorization.

ZiroCraft Central Platform is a separate internal control plane for shared internal operator identity, six platform roles, platform permission governance, product/tenant lifecycle coordination, subscriptions/billing governance, support grants, security and ecosystem audit.

Central Platform does not become a monolith and does not directly connect to product databases. It communicates with products through authenticated, narrowly scoped product management APIs/adapters. A product must remain usable for ordinary business operations when Central Platform is unavailable; only control-plane-dependent management operations may be unavailable or safely queued.

**This document is a target architecture, not authorization to deploy Central Identity/Central Platform or change WMS Stage 16.**

## 2. Non-negotiable security-plane separation

### Platform control plane

Owns internal ZiroCraft operator authentication and global governance:

- shared operator identity and authentication;
- the agreed six-role vocabulary and centrally governed permission policy;
- product registration and product/tenant lifecycle coordination;
- subscription, plan, invoice and payment governance;
- support grant approvals/revocation;
- platform security policy, incident governance and platform audit;
- product management API credentials, client registrations and adapter contracts.

### Product data plane

Each product remains the authority for:

- customer identities and credentials;
- product tenants, memberships and customer-facing role assignments;
- product permissions and business authorization;
- product business records, operational workflows and audit;
- tenant-level settings, locale, timezone, currency and entitlements enforcement.

The following distinctions are absolute:

- `PLATFORM_ADMIN` is not `TENANT_ADMIN`.
- `PLATFORM_OWNER` is not POS Owner or WMS Tenant Owner.
- A tenant owner never becomes a platform owner through tenant bootstrap or role inheritance.
- Platform roles do not authorize warehouse, POS sales, CMS content or other customer business operations.
- A website content editor is not a Platform Administrator.
- CMS SaaS site/customer administration is not official website publishing administration.
- Support grants never imply standing database access, unrestricted impersonation, or unrestricted customer-data access.

## 3. Agreed internal Platform Role Vocabulary

The following six codes and their intended internal governance boundaries are the agreed ZiroCraft Platform Role Vocabulary. This is an architecture/governance decision, not evidence that a shared canonical role-catalogue service is deployed. WMS currently contains transitional local role records; Central Identity and Central Platform services are not implemented. Products must not define independent meanings or product-specific variants of these codes.

| Role | Governance responsibility | Explicit boundary |
|---|---|---|
| `PLATFORM_OWNER` | Highest governance authority, ecosystem oversight, operator governance, selected high-risk approvals and emergency policy | No routine product operations or permanent unrestricted customer-data access |
| `PLATFORM_ADMIN` | Platform configuration and product/tenant lifecycle coordination | Not a tenant administrator; no automatic customer-data access |
| `PLATFORM_SUPPORT` | Customer support through approved, scoped, time-limited grants | No standing impersonation, direct DB access or unrestricted support |
| `PLATFORM_BILLING_ADMIN` | Plans, subscriptions, invoices and future payment operations | No inventory, tenant identity or warehouse authority |
| `PLATFORM_SECURITY_ADMIN` | Security policy, security operations and incident response | No default business-data access |
| `PLATFORM_AUDITOR` | Read-only audit and compliance evidence | No mutation or support access by virtue of auditor role |

A role code is not a permission. In the target architecture, the canonical platform service will own role-to-permission mappings and delegation rules; that shared service and the complete six-role permission matrix are not implemented yet. Products must validate the issuer, audience, scope, token purpose and product-side resource policy; they must not interpret an untrusted role string as authorization.

## 4. Current WMS implementation assessment

Detailed evidence and source drift are in [WMS Central Platform Source Audit](../audits/wms-central-platform-source-audit-2026-11-30.md).

| Capability | Status | Current evidence / limitation |
|---|---|---|
| Separate platform operator persistence | IMPLEMENTED | V29 platform operator tables/repository are separate from tenant users and memberships, but currently live in WMS schema/runtime |
| Six platform role records | IMPLEMENTED | V29 seeds all six role codes in WMS database |
| Shared canonical ownership across products | DOCUMENTED ONLY | No Central Platform service/repository has been established; WMS-local V29 is currently the persistence owner |
| Complete role-to-permission policy for all six roles | PARTIAL | V29 defines permissions; V33 seeds initial permissions only for PLATFORM_OWNER; remaining role policies are not proven complete |
| Platform authentication primitives | PARTIAL | Credential use case and token service exist; login/MFA lifecycle HTTP orchestration and confirmed production throttle adapter are missing |
| Platform JWT/filter-chain boundary | PARTIAL | Separate platform decoder/config/filter chain exists, conditional on explicit property; disabled by default |
| Platform authorization evaluator | IMPLEMENTED | Current persisted grants, fail-closed on lookup errors, fresh MFA for HIGH/CRITICAL permissions |
| Platform operator role governance | IMPLEMENTED | Delegation ceiling, no self-assignment, no routine PLATFORM_OWNER assignment, expiry and audit |
| Tenant lifecycle authorization | IMPLEMENTED | Platform application service derives actor from platform principal and evaluates action-specific permission |
| Platform management HTTP API | PARTIAL | Versioned controller includes read, role assignment/revocation, tenant lifecycle and support-grant routes; not a complete ecosystem management API |
| Support grant governance | IMPLEMENTED | Independent approval, revocation, tenant binding, maximum four-hour window and audit |
| Support grant customer-data consumer | PARTIAL | Only TENANT_METADATA_READ consumer exists; no warehouse, inventory, POS, customer identity or financial access |
| Platform MFA/recovery | PARTIAL | Persistence and token MFA claim requirements exist; complete login, enrollment, TOTP challenge, recovery and step-up HTTP workflows not established |
| Platform audit | PARTIAL | Platform audit/authentication event persistence and transactional writes exist; centralized tamper-resistant cross-product audit ingestion is not established |
| Central Identity Service | NOT IMPLEMENTED | No central identity authority or OIDC issuer has been established |
| Central Platform Console | NOT IMPLEMENTED | No central internal console established |
| Product management adapters for POS/WMS/CMS | DOCUMENTED ONLY | WMS API is currently local to WMS runtime; no canonical cross-product adapter contract implementation |
| Billing/subscription operations | NOT IMPLEMENTED | Role/permission vocabulary does not constitute billing functionality |

## 5. WMS runtime and data ownership

Current WMS platform code is located under `com.zirocraft.zirologistics.wms.platform`, uses the `wms` Spring profile and stores platform operators, roles, permissions, grants, support grants and audit records in the WMS database via WMS migrations.

This is a useful first-product implementation and a transitional architecture, not the desired permanent ownership boundary. The current WMS platform API and its platform identity persistence must eventually be extracted, delegated or adapted to Central Platform under a controlled migration. WMS product tenants, users, memberships, warehouse records and operational RBAC remain WMS-owned.

WMS tenant bootstrap creates a tenant owner and tenant membership; it must never provision a platform operator or assign a platform role.

Central Platform must not read WMS MySQL directly. Future platform metadata and lifecycle coordination must use a WMS-owned management adapter with explicit operations and safe projections. Warehouse transactions and inventory data remain inaccessible unless a separately reviewed, narrowly scoped support consumer is approved.

## 6. Proposed logical services and domains

Logical hostnames are proposals only:

- `identity.zirocraft.com` — Central Identity issuer, operator authentication, MFA, recovery, session/token lifecycle.
- `platform.zirocraft.com` — Central Platform console and control-plane APIs.

Logical services:

1. **Central Identity:** internal operator directory, credential lifecycle, OIDC/OAuth2 authorization server, MFA and step-up, recovery, token/session revocation and audit.
2. **Central Authorization/Governance:** canonical role/permission policy, role delegation, approvals, product registry, support grants, subscription governance and platform audit.
3. **Central Platform Console:** user interface for internal operator workflows; it has no direct database connection to products.
4. **Product management adapters:** product-owned APIs that expose narrowly scoped management capabilities and enforce local invariants.
5. **Product data planes:** existing POS, WMS and CMS customer-facing identity and business operations.

The logical services may initially be deployed together or separately; the security and data ownership boundaries must remain explicit regardless of deployment topology.

## 7. Proposed identity and token contracts

Central Identity should use OIDC for interactive internal operator authentication and OAuth2 access tokens for API access where appropriate.

A platform operator token is for Central Platform control-plane APIs. A product-management token is separately audience-bound to one product adapter. Never forward a generic platform bearer token to every product.

Required validation by each receiving service:

- trusted issuer and key set;
- exact audience for that API/product;
- signature and allowed algorithm;
- expiry and not-before;
- token purpose / token type;
- client identity and service-to-service authentication where applicable;
- explicit scopes and resource binding;
- current local product state and local authorization;
- correlation/request identifiers and idempotency for mutations.

Prefer short-lived access tokens, asymmetric signing, key rotation, bounded caching and revalidation for sensitive actions. Sensitive operations require fresh MFA/step-up. For critical actions, apply dual control where policy requires a second authorized approver.

Products must fail closed for protected management operations when token validation or required authorization state is unavailable. Ordinary product business requests must not synchronously call Central Platform for every request; use product-local authorization and safe, bounded policy/entitlement synchronization.

See [Central Platform Product Adapter Contract](../security/central-platform-product-adapter-contract.md).

## 8. Product management API boundary

Central Platform may request management operations through a product-owned API. It must not connect directly to product databases.

A product adapter should expose only allowlisted management operations such as:

- report product identity/version/health and integration capability;
- provision or suspend/reactivate a product tenant when the product's lifecycle policy allows;
- read minimal tenant operational metadata;
- synchronize subscription entitlement snapshots;
- return audit references and operation status.

The adapter must not expose arbitrary SQL, generic CRUD, raw user/credential records, warehouse inventory, POS transaction details or CMS content by default.

Every mutation requires authenticated service identity, exact audience, scoped permission, canonical product/tenant identifier, idempotency key, correlation ID, reason/approval where required, local transaction and local audit. Replayed requests must return the original result or a safe conflict, not duplicate the action.

## 9. Support access boundary

A platform support grant must specify:

- requesting and approving internal operators, with segregation of duties;
- one exact product and tenant;
- purpose and human-readable justification;
- explicit allowlisted read scope;
- start time, expiry and revocation;
- fresh MFA/step-up;
- per-access audit event and correlation ID.

A grant is not a bearer credential and must not bypass the product adapter's authorization. The product verifies the grant/authorization context and enforces the exact data projection locally. Mutation access is excluded by default. Emergency access must be separately governed, time-limited, approved or break-glass controlled, and reviewed after use.

## 10. Audit, observability and incident handling

Central Platform owns global operator and governance audit. Each product owns business and product-security audit. Product adapters emit correlated, privacy-minimized audit evidence to Central Platform through an authenticated ingestion contract or durable asynchronous delivery.

Audit records should include actor/service identity, product, tenant reference, action, permission/scope, outcome, reason, operation/idempotency reference, correlation ID and UTC timestamp. Never log passwords, bearer tokens, private keys, TOTP seeds, recovery codes or raw sensitive payloads.

Use durable outbox/retry for cross-service audit delivery; do not make a normal warehouse transaction fail solely because a central audit sink is temporarily unavailable if local durable audit evidence has been committed under policy. High-risk governance operations may require durable local audit before success.

## 11. Migration strategy from WMS-local platform foundation

1. **Inventory and freeze contracts:** finish Stage 16 WMS security hardening; inventory WMS platform tables, services, API routes, permissions, audit and tests. No identity migration yet.
2. **Central Identity design:** define canonical operator identity, OIDC issuer, MFA/recovery, key management, lifecycle, revocation and audit contracts. Do not deploy until approved.
3. **Central governance design:** operationalize the agreed six-role vocabulary with a reviewed permission catalogue, delegation rules, dual control, product registry and support-grant contracts. Review the complete role-to-permission policy.
4. **Adapter-first compatibility:** build a WMS product management adapter while WMS retains its local database and business authorization. No direct database sharing.
5. **Shadow/compatibility phase:** validate identity mapping and signed audience-specific tokens in non-production. Existing WMS platform auth remains authoritative until a cutover plan is approved.
6. **Controlled operator migration:** reconcile operators, role assignments, credential/MFA enrollment, recovery, audit references and revocation. Require explicit approval, rollback and incident plan. Never auto-convert tenant users/owners to platform operators.
7. **Cutover and decommission:** only after security/operational evidence, move global operator authentication/governance authority to Central Platform; retain product-local adapter enforcement and remove WMS-global ownership through reviewed migrations.
8. **POS/CMS onboarding:** audit each repository independently and implement its own adapter without importing WMS identity or database dependencies.

No phase authorizes destructive migrations, auth replacement, operator migration or deployment without explicit approval.

## 12. Testing and release gates

Required before any product integration is enabled:

- issuer/audience/signature/expiry/not-before/token-purpose positive and negative tests;
- tenant token rejected by platform endpoints and platform token rejected by product business endpoints;
- product A token rejected by product B adapter;
- scope, tenant, product and client binding tests;
- disabled/inactive operator, credential revocation, key rotation and stale policy tests;
- support grant expiry, revocation, wrong product/tenant/scope, approval separation and audit tests;
- idempotency/replay and correlation propagation;
- service-to-service authentication and secret rotation;
- product-local DB isolation and no cross-product DB access;
- degraded Central Platform availability tests proving ordinary product workflows remain independent;
- migration rehearsal, rollback and audit reconciliation.

CI must run unit, integration (real supported DB), HTTP/security, contract, DAST, SAST/CodeQL, dependency vulnerability and migration validation. No claim of readiness from documentation or unit tests alone.

## 13. Documentation/source drift

Known drift in existing WMS documents is tracked in the [source audit](../audits/wms-central-platform-source-audit-2026-11-30.md). The canonical platform administration, authentication and authorization references now describe the bounded production controller and the single metadata-only support consumer. Dated reviews that recorded the earlier absence of controllers/consumers are explicitly marked historical. This architecture and the source audit are the current consolidated baseline; remaining historical snapshots must retain their original evidence scope and must not be used as current implementation instructions.

## 14. Explicit non-goals for current WMS Stage 16

- no Central Identity deployment or issuer;
- no Central Platform console or production domain;
- no POS/CMS repository changes or assumed audit status;
- no cross-product database or shared customer identity;
- no replacement of WMS tenant authentication;
- no operator account/bootstrap provisioning;
- no MFA global enablement;
- no billing/payment implementation;
- no POS–WMS runtime integration;
- no destructive migration or role redefinition.

Stage 16 continues independently. Architecture readiness does not close any Stage 16 security gate.
