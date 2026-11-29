# Central Platform Product Adapter Contract

**Status:** DOCUMENTED ONLY — target contract, not implemented  
**Date:** 2026-11-30

## 1. Purpose

Define the narrow boundary between ZiroCraft Central Platform and independently deployable product data planes (POS, WMS, CMS and future products). This contract does not authorize endpoint implementation or production deployment.

## 2. Ownership

Central Platform owns global internal operators, the six canonical platform roles, platform permission governance, product registry, platform support-grant policy, subscription governance and global operator audit.

Each product owns customer users, tenants, memberships, product roles/permissions, product data, business workflows, product security enforcement and product audit.

Central Platform MUST NOT query or mutate product databases directly. Each product exposes a product-owned adapter/API and validates all incoming requests locally.

## 3. Authentication profile

Interactive internal operator authentication uses Central Identity (target OIDC). Product adapter calls use service-to-service OAuth2 client credentials or an equivalently strong workload identity. The access token must be:
- signed by a trusted Central Identity key;
- issued by the configured trusted issuer;
- audience-bound to exactly one product adapter;
- short-lived and purpose-bound;
- bound to a registered client/service identity;
- scoped to the requested adapter operation;
- validated for signature, algorithm, expiry, not-before, issuer, audience and token purpose.

A generic platform console session token must not be accepted as a product adapter token. A token for WMS must not be accepted by POS or CMS. Products must not trust a role string without validating the token and enforcing local resource policy.

## 4. Request context

Every request must carry:
- canonical operation identifier;
- correlation ID;
- idempotency key for mutations;
- exact product and tenant reference;
- explicit scope/operation;
- actor or calling service identity;
- reason and approval reference for sensitive operations.

Never accept actor identity, permission grants or tenant binding as untrusted fields that override authenticated claims. The adapter derives the authenticated caller from the verified security context and cross-checks requested resource identifiers against product-local persistence.

## 5. Initial operation catalogue

| Operation | Default classification | Contract |
|---|---|---|
| Product capability/health read | Read-only | Expose version, availability and supported adapter contract only |
| Tenant metadata read | Read-only scoped | Minimal operational metadata; no customer records |
| Tenant provision | High risk mutation | Product-local tenant creation policy, idempotency, explicit approval and audit |
| Tenant suspend/reactivate | High risk mutation | Product-local lifecycle transition and audit |
| Entitlement snapshot sync | Controlled update | Signed/versioned plan snapshot; product remains enforcement authority |
| Audit evidence export | Read-only | Privacy-minimized event references and correlation metadata |

No generic CRUD, SQL, arbitrary query, customer identity dump, inventory data, POS transactions, CMS content, or tenant impersonation endpoint is allowed by default.

## 6. Support grant contract

A support grant must be issued/approved by Central Platform and bound to one product, one tenant, one purpose, one or more explicit allowlisted scopes, a start time, expiry and revocation state. Require independent approval where policy mandates it and fresh MFA for sensitive access.

The grant is authorization context, not an access token and not a substitute for product-local permission checks. The product adapter must verify the grant state/signature or call an authenticated grant-verification API under a bounded, revalidated policy. Every access is audited locally and correlated centrally.

Default scopes are read-only. Mutation, customer identity, financial, inventory and operational data scopes require separate threat modelling, explicit approval, a dedicated local consumer and negative/positive integration tests. A support grant never authorizes direct database access.

## 7. Failure and availability

Ordinary product business operations must not synchronously depend on Central Platform. Product-local authentication, authorization and business workflows remain available independently.

If Central Platform is unavailable:
- reject or defer new platform governance mutations safely;
- do not accept expired or unverifiable credentials;
- allow ordinary product operations under product-local policy;
- use bounded cache only for explicitly low-risk metadata and non-sensitive policy;
- revalidate high-risk permissions, support grants, revocations and sensitive operations;
- preserve local audit and durable outbox delivery for later central ingestion.

No indefinite stale authorization cache is permitted.

## 8. Idempotency, audit and observability

Mutations require a unique idempotency key scoped by product, operation and caller. Store request digest and outcome so same-key/same-request retries are safe; same-key/different-request reuse is rejected.

Propagate correlation IDs across Central Platform and product adapters. Record actor/service identity, product, tenant reference, action, scope, outcome, reason, operation reference, idempotency key reference and UTC time. Do not log tokens, secrets, credentials or raw sensitive payloads.

Use transactional product-local audit and an outbox for central audit delivery. Define retry, dead-letter, reconciliation and alerting.

## 9. Required conformance tests

- Wrong issuer, signature, algorithm, audience, expiry, not-before or token purpose is rejected.
- Tenant/customer token cannot call adapter governance routes.
- WMS token cannot call POS/CMS adapter and vice versa.
- Unregistered service client or missing scope is rejected.
- Cross-tenant and cross-product identifiers are rejected without existence disclosure.
- Support grant with wrong product/tenant/scope, expired/not-started/revoked state or stale MFA is rejected.
- Revocation and permission changes take effect within documented bounds.
- Mutation replay is idempotent; changed payload under same key is rejected.
- Central Platform outage does not break ordinary product business requests.
- Product database credentials are never shared with Central Platform.

## 10. Current implementation status

DOCUMENTED ONLY. This contract does not claim that Central Identity, Central Platform, OIDC issuer, service-to-service clients, adapter endpoints, support-grant federation, central audit ingestion or conformance suites exist.
