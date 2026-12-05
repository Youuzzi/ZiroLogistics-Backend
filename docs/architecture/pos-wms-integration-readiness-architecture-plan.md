# POS–WMS Integration Readiness & Architecture Plan

**Document status:** Preparation / architecture proposal; not an implementation specification approved for execution.
**Repository evidence baseline:** WMS `main` at `02f3f73523d960c1cf781d82b9873140d627241c` (2026-12-05 source/test audit and documentation reconciliation).
**Product scope audited:** ZiroCraft WMS repository only. POS repository has not been audited for this document.
**Implementation status:** No POS–WMS integration is implemented or authorized by this document.
**Change policy:** This document does not authorize migrations, tables, endpoints, services, events, credentials, partner links, or runtime behavior.

### 2026-12-05 WMS-only evidence reconciliation

The source baseline has advanced since the original review. PR #433 adds tenant MFA recovery-code persistence; #524 adds tenant MFA enrollment orchestration foundations; #531 adds opt-in platform login-throttle persistence/adapter; #532/#533 add narrow authenticated HTTP boundary evidence. These remain internal WMS security/control-plane capabilities and do not provide POS/WMS integration identity. Bounded Platform management APIs are not external partner APIs and do not establish cross-product tenant mapping, invitation, or machine-to-machine trust. No POS repository was audited, and no integration runtime capability is implemented or authorized by this document.


## 1. Purpose and strategic direction

ZiroCraft POS and ZiroCraft WMS are separate, equal, independently deployable products. Customers may adopt either product alone or use both where business needs justify it. Future communication is optional and must not make either product a runtime, database, identity, or deployment dependency of the other.

The long-term objective is controlled collaboration between business organizations, including a store or restaurant that requests replenishment from a supplier operating its own WMS. Integration must preserve each product's domain authority, tenant isolation, authorization, auditability, and independent availability.

This plan records architectural principles, WMS-side evidence, unverified assumptions, and decisions that require owner approval. It is deliberately not a cross-repository readiness verdict.

## 2. Product independence principles

1. POS and WMS retain separate backends, databases, domain models, tenants, authentication/authorization boundaries, deployment lifecycles, and operational workflows.
2. Neither product calls the other's database or shares internal numeric identifiers.
3. Either product remains fully usable when the other is absent, disconnected, degraded, or not subscribed.
4. Integration is an explicit opt-in capability, not a prerequisite for POS sales or WMS warehouse operations.
5. Integration traffic is authenticated and authorized as an external business relationship, not treated as a trusted internal tenant session.
6. Product-local customer, supplier, item, stock, and document identities remain product-local. Cross-product mappings use explicit external references.
7. Each side remains authoritative for its own inventory and business state. A message is a request or observation, not an implicit command to mutate the other product's domain.

## 3. Supported adoption scenarios

| Scenario | Intended behavior | Readiness |
|---|---|---|
| POS standalone | POS manages outlet sales and outlet inventory without WMS. | Product behavior not audited here. |
| WMS standalone | WMS manages warehouse inventory and workflows without POS. | WMS workflow modules are present; Stage 16 security hardening remains active. |
| POS + WMS, same company | Separate product tenants may be linked by an explicitly approved business relationship. | Not implemented / relationship mapping not verified. |
| POS + WMS, different companies | A buyer's POS tenant can request supply from a supplier's WMS tenant, with supplier approval and scoped access. | Not implemented / cross-company relationship not verified. |

No scenario should require merging tenants or granting one product unrestricted access to the other's tenant.

## 4. Business relationship model

A future relationship should be explicit, directional where appropriate, consent-based, revocable, and auditable. It should identify the two organizations and the permitted business purpose without exposing their internal user accounts or granting general tenant access.

Potential relationship states for later design include invitation pending, active, suspended, revoked, and expired. These are conceptual states only; they are not current WMS states or schema requirements.

### 4.1 Direct invitation

Potential flow:
1. A buyer/store/restaurant identifies a supplier using a verified business channel.
2. The buyer sends an invitation containing the intended business purpose and requested capabilities.
3. The supplier authenticates independently in its own product and reviews the requesting organization.
4. An authorized supplier representative accepts or rejects.
5. Both sides persist their own local relationship reference and audit the decision.
6. Either side can suspend or revoke according to an agreed policy.

Invitation acceptance must not silently create broad API permissions or transfer ownership of inventory/customer data.

### 4.2 Supplier discovery / directory

A future directory may let businesses discover suppliers and request a relationship. Discovery must expose only explicitly published business profile data. Search visibility must not imply a relationship, tenant membership, inventory visibility, or permission to place orders.

**Open decisions:** directory operator and data controller; profile verification; public/private fields; listing eligibility; abuse reporting; geographic and category filters; subscription/entitlement requirements; invitation limits; relationship termination semantics.

## 5. Inventory ownership and domain authority

| Business fact | Authoritative product | Rule |
|---|---|---|
| POS sale, payment and outlet transaction | POS | WMS must not create or alter a POS sale. |
| Outlet on-hand and outlet receiving | POS | POS records local receipt and owns outlet stock. |
| Warehouse on-hand, reservations and ledger | WMS | POS cannot directly decrement, reserve, or post warehouse stock. |
| Warehouse picking, packing and shipment | WMS | WMS controls fulfillment and shipment state. |
| Replenishment request intent | Requesting product / buyer organization | A request is not a stock movement or reservation. |
| Fulfillment acceptance and warehouse execution | WMS | WMS may accept, partially accept, reject, or backorder according to approved rules. |
| Outlet receipt confirmation | POS | POS confirms actual received quantity and updates outlet inventory. |

The WMS source documents that inventory changes are delegated to `WmsInventoryPostingService`; workflow services are not intended to write balances or ledger directly. WMS inbound receiving, outbound shipment, picking, packing, shipping, inter-warehouse transfer, and replenishment modules exist. These are warehouse capabilities, not evidence of POS integration.

## 6. Replenishment and fulfillment lifecycle proposal

A future cross-product lifecycle could be:

1. POS detects an outlet replenishment need from POS-owned stock and policy.
2. POS creates a replenishment request with a stable buyer-side request identity and line-level item references.
3. The request is transmitted to the supplier's WMS through an authenticated, versioned integration boundary.
4. WMS resolves the external buyer relationship and mapped item identities; it validates supplier consent, scope, status, and business rules.
5. WMS records an inbound external request for review. Receipt must not automatically reserve stock.
6. An authorized WMS actor accepts, partially accepts, rejects, or proposes a fulfillment quantity/date.
7. Only WMS may reserve warehouse stock and create/execute its own outbound workflow.
8. WMS performs allocation, picking, packing, and shipment using its existing workflow controls.
9. WMS publishes shipment and line-level fulfillment status through a reliable outbound integration mechanism.
10. POS receives status updates, matches them to the originating request, and records expected delivery.
11. POS records actual outlet receiving quantities and discrepancies; POS inventory changes only through POS's own receiving workflow.
12. Both sides retain traceable references to the other side's request and shipment without sharing database identities.

Partial fulfillment, substitutions, cancellations, returns, damaged goods, short shipments, and dispute handling need explicit contracts before implementation.

**Important:** Current WMS replenishment is an internal warehouse capability. `WmsReplenishmentPlanningService` describes planning as creating work documents only, without reservation or inventory posting. `WmsReplenishmentTaskService` executes same-warehouse replenishment tasks and delegates stock movement to inventory posting. It is not an external supplier-order protocol.

## 7. Tenant identity and business relationship mapping

WMS currently resolves operational access through its authenticated principal, tenant membership, and persisted permissions. Operational services apply tenant predicates and tenant-owned references. This is a product-local authorization model.

A future integration must not:
- accept a caller-supplied tenant ID as proof of authority;
- treat a POS tenant ID as a WMS tenant ID;
- map users or memberships across products by matching email;
- expose internal database primary keys;
- infer a business relationship from matching names, domains, or tax identifiers alone.

A later design may require opaque integration identities and explicit mapping records for:
- local tenant identity;
- remote product and remote organization identity;
- relationship identity and state;
- product-local item identity ↔ partner item reference;
- buyer request ↔ supplier fulfillment document;
- integration credential identity and granted scopes.

These are design concepts, not a recommendation to create tables now. Mapping lifecycle, uniqueness, ownership, data retention, and conflict resolution remain open decisions.

## 8. Authentication and authorization

The WMS repository has a tenant JWT/security boundary, tenant membership permission checks, and a separate platform control-plane security boundary. These are intended for WMS product users and platform operators; they do not establish an external POS-to-WMS authentication contract.

A future integration should use machine-to-machine credentials or an equivalent explicitly approved trust mechanism, with:
- separate credentials per product installation / relationship;
- audience and issuer validation;
- narrow, relationship-scoped capabilities;
- credential rotation and revocation;
- replay protection and rate limits;
- explicit authorization for each operation and resource;
- fail-closed behavior when relationship or permission state cannot be verified;
- audit attribution to integration identity and originating business relationship.

A remote integration identity must never become a tenant owner, platform operator, or human membership by implication. Human approval remains necessary for sensitive supplier-side decisions.

**Open decisions:** OAuth 2.1 client credentials vs signed requests; token issuer; credential custody; key rotation; mutual TLS; tenant relationship scope model; MFA/step-up expectations for human approval; service identity lifecycle.

## 9. API contract and versioning

No dedicated POS–WMS external integration API contract was verified in the WMS source reviewed for this document. Existing WMS APIs and service commands are product-local workflow interfaces and must not be assumed to be safe external contracts.

A future contract should define:
- explicit integration namespace and version, independent of internal controller routes;
- stable public identifiers and documented enum values;
- schema compatibility and deprecation policy;
- request validation and maximum payload/batch sizes;
- per-operation authorization scopes;
- pagination and filtering limits for any read APIs;
- error taxonomy distinguishing invalid request, unauthorized, forbidden, conflict, not found, rate limited, and transient server failure;
- contract examples and generated client compatibility tests.

Versioning policy, supported version window, compatibility guarantees, and whether synchronous APIs or asynchronous messaging lead the first release remain open decisions.

## 10. External references, idempotency, correlation and audit

WMS source already uses public IDs and, in several operational commands, UUID request IDs for duplicate protection and audit correlation. Some business documents also carry an `external_reference`. Examples include outbound shipment, inbound receipt, and inter-warehouse transfer. These fields do not by themselves constitute a cross-product identity or end-to-end idempotency protocol.

A future contract should distinguish:
- `external_reference`: partner-provided business reference, not necessarily unique globally;
- `idempotency_key`: stable caller-generated key scoped to integration identity + operation;
- `correlation_id`: trace identifier shared across messages and workflow hops;
- `causation_id`: identifier of the event/request that caused the current message;
- local public document ID: opaque identifier owned by the receiving product.

Audit should record authenticated integration identity, relationship, operation, local tenant, remote reference, outcome, and relevant correlation metadata without storing secrets or unnecessary personal data.

Retention, PII minimization, audit export, and cross-product trace lookup require a separate decision.

## 11. Retry, delivery and failure handling

The current WMS workflows demonstrate transactional request deduplication in selected commands, but no cross-product delivery guarantee, inbox/outbox, webhook dispatcher, or message broker contract was established by this review.

Future integration design must explicitly handle:
- at-least-once delivery and duplicate messages;
- idempotent command acceptance;
- transient retries with bounded exponential backoff and jitter;
- permanent failures and dead-letter/manual recovery;
- out-of-order status updates and version checks;
- timeout with unknown outcome;
- partner unavailability and circuit breaking;
- credential revocation during queued delivery;
- relationship suspension while requests are in flight;
- poison messages and schema incompatibility;
- reconciliation after prolonged disconnect.

Do not claim exactly-once delivery. A realistic design is durable at-least-once delivery plus idempotent processing and reconciliation. Whether to use transactional outbox/inbox, queue infrastructure, or signed webhooks is an open decision after operational requirements and hosting constraints are known.

## 12. Shipment and receiving confirmation

WMS has an outbound workflow through allocation, release, picking, packing, sealing/completion, and shipping. WMS also has inbound receipt creation and posting. These are separate warehouse workflows and are not yet a verified cross-product shipment-to-POS-receiving protocol.

A future shipment message should include a stable WMS shipment reference, buyer request reference, shipment version/status, line references, item mappings, quantities and UOM, shipped time, carrier/tracking information when available, and correction/cancellation semantics.

POS receiving should confirm actual quantities by line, including accepted, damaged, short, rejected, and substituted quantities where supported by POS policy. Receipt confirmation must not rewrite WMS shipment history. Discrepancies should be communicated as separate, auditable facts and reconciled by authorized users.

## 13. Integration testing strategy

Before implementation, establish contract tests independent of either product's internal database schema. During implementation, test at minimum:

- standalone POS and standalone WMS behavior with integration disabled;
- same-company and cross-company relationship approval and revocation;
- tenant A credentials attempting tenant B resources;
- unlinked, expired, suspended, and revoked relationships;
- least-privilege scope enforcement and data minimization;
- item mapping missing, ambiguous, inactive, or changed;
- duplicate request, duplicate webhook/message, and concurrent delivery;
- timeout with unknown outcome and safe retry;
- out-of-order status and stale version;
- partial acceptance, partial fulfillment, cancellation and correction;
- shipment notification and POS receiving confirmation;
- audit completeness and correlation across products;
- one product unavailable while the other continues standalone operation;
- schema/API version compatibility and migration/rollback behavior.

Use disposable MySQL integration tests for WMS persistence invariants and the POS repository's own supported test infrastructure for POS invariants. Add end-to-end tests only after both repositories have verified contract adapters. Never make tests depend on shared production databases.

## 14. Implementation stages after product readiness

| Stage | Deliverable | Entry gate |
|---|---|---|
| 0. Dual-product audit | Source-backed POS and WMS readiness reports, gap matrix, security review | Both standalone product milestones agreed |
| 1. Contract and threat model | Approved relationship, identity, API/event, data ownership and failure contracts | Product owners approve open decisions |
| 2. Relationship foundation | Invitation/consent, directory publication policy, relationship lifecycle | Authorization and privacy review passed |
| 3. Integration identity | Machine identity, credential lifecycle, narrow scopes and audit | Threat model and key operations approved |
| 4. Request exchange | Versioned replenishment request acceptance and idempotency | Contract tests and failure model ready |
| 5. WMS fulfillment bridge | Mapping to WMS-owned reservation/outbound workflows | WMS operational workflows and security gates green |
| 6. Shipment status exchange | Reliable status publication and reconciliation | Delivery semantics and audit evidence verified |
| 7. POS receiving bridge | POS-owned receipt confirmation and discrepancy workflow | POS inventory ownership verified |
| 8. Controlled pilot | Opt-in pilot with monitoring, rollback, support and reconciliation | Explicit business/customer approval |
| 9. General availability | Operational SLOs, support model, entitlement and lifecycle policy | Pilot exit criteria and security sign-off |

No stage is authorized by this plan. Each requires a separately approved scope, implementation PRs, security review, integration tests, and release gate.

## 15. Source-backed WMS readiness inventory

Evidence is classified as:
- **Implemented:** source implementation exists and is identifiable in the reviewed WMS baseline.
- **Partially implemented:** a related internal capability exists, but it does not satisfy the proposed cross-product requirement.
- **Documented:** a design or policy exists, but the corresponding external integration behavior was not verified.
- **Not implemented / not verified:** no implementation was established by this scoped source review.
- **Not audited:** outside the repository scope of this document.

| Capability | WMS evidence at baseline | Classification for POS–WMS integration |
|---|---|---|
| Standalone WMS runtime | WMS runtime profile and WMS-scoped application modules | Implemented as WMS product capability; full release readiness remains subject to Stage 16 |
| Tenant identity and membership | Authenticated tenant principal and membership permission boundary | Implemented internally; external organization mapping not implemented |
| Tenant isolation | Tenant predicates and MySQL tenant-boundary test suites across workflow modules | Implemented in reviewed areas; Stage 16 still has open verification work |
| Platform control plane | Separate platform security/API and persisted permission model | Implemented in reviewed scope; not an integration identity provider |
| Supplier/customer master data | Tenant-owned business partner records with supplier/customer roles used by inbound/outbound workflows | Implemented locally; cross-tenant relationship and shared directory not implemented |
| Inbound receipt | Tenant-scoped receipt/line workflow and inventory posting boundary | Implemented internally; external POS order intake not verified |
| Outbound shipment | Tenant-scoped shipment, allocation and release workflow | Implemented internally; external request correlation protocol not implemented |
| Picking/packing/shipping | Workflow services and shipment state transitions | Implemented internally; external shipment event delivery not verified |
| Inventory ownership boundary | Inventory posting service owns stock movements; operational workflows delegate posting | Implemented internally; POS ownership model not audited |
| Internal replenishment planning | Rule-based planning creates work documents without reserving/posting inventory | Implemented internally; supplier-facing replenishment exchange not implemented |
| Internal replenishment execution | Same-warehouse replenishment task confirmation/reversal through posting boundary | Implemented internally; cross-company fulfillment not implemented |
| Inter-warehouse transfer | Same-tenant source/destination warehouse transfer, request IDs, audit and inventory posting | Implemented internally; cross-tenant supplier transfer is not established |
| External references | `external_reference` in selected WMS documents | Partially implemented; no global partner mapping semantics verified |
| Idempotency | UUID request IDs and command records in selected WMS workflow operations | Partially implemented; no cross-product deduplication contract |
| Correlation ID | Request IDs appear in selected command/audit paths | Partially implemented; no end-to-end cross-product correlation contract verified |
| Integration API versioning | Existing product-local WMS API routes/contracts | Not implemented as a dedicated external integration API |
| Machine-to-machine integration identity | No dedicated POS integration client/credential contract verified | Not implemented / not verified |
| Business invitation / consent | No cross-company supplier invitation lifecycle verified | Not implemented / not verified |
| Supplier directory / discovery | No public supplier discovery directory verified | Not implemented / not verified |
| Inbox/outbox or reliable message delivery | No cross-product delivery adapter or delivery guarantee verified | Not implemented / not verified |
| POS receiving confirmation | WMS inbound receipt exists; POS source is outside scope | Not audited |
| POS standalone, POS inventory and POS security | POS repository not inspected | Not audited |

### 15.1 Key WMS source references reviewed

- `WmsInboundReceivingService`: tenant-scoped receipt operations and inventory posting boundary.
- `WmsOutboundShipmentService`: tenant-scoped shipment, customer partner reference, allocation and release.
- `WmsInterWarehouseTransferService`: same-tenant source/destination warehouse checks, request IDs, command recording and audit.
- `WmsReplenishmentPlanningService`: rule-based planning; class documentation states planning does not reserve or post inventory.
- `WmsReplenishmentTaskService`: same-warehouse task execution and inventory posting delegation.
- `WmsInventoryPostingService`: authoritative WMS inventory mutation boundary.
- Existing WMS architecture docs: `business-workflows-and-reporting.md`, `wms-inventory-core-architecture.md`, `tenant-isolation-and-authorization.md`, and `platform-authentication-contract.md`.

This inventory is a scoped source review, not a complete line-by-line audit of every controller, migration, runtime profile, deployment manifest, or test in the repository. Revalidate all statuses against the latest main commit before implementation.

## 16. Open decisions requiring product-owner approval

1. Which legal/business identity is authoritative for relationship verification, and what evidence is required?
2. Can one POS tenant link to multiple supplier WMS tenants, and can one supplier serve many buyers?
3. Is the relationship strictly bilateral, or can a platform directory broker discovery without gaining business-data access?
4. Which party initiates, approves, suspends, and terminates a relationship?
5. What supplier data may be published in discovery, and what verification/anti-abuse controls are required?
6. What is the first supported integration use case: replenishment request only, or also catalog/availability quotation?
7. How are products, variants, UOM, packaging and substitutions mapped between independent catalogs?
8. Is fulfillment acceptance manual, policy-driven, or both?
9. What are the reservation expiry, backorder, partial fulfillment, cancellation and return rules?
10. Which machine-to-machine authentication protocol and credential custody model will be used?
11. Are webhooks, a message broker, or a hybrid required for the first release?
12. What delivery/retry SLO, retention, replay window and reconciliation process are required?
13. Which product owns integration billing, entitlement, support and dispute handling?
14. What data residency, privacy, retention, export and deletion obligations apply?
15. What pilot scope and rollback conditions are acceptable?

No answer is assumed by this document.

## 17. Current decision and next gate

**Current decision:** Preserve POS and WMS as independent products. Do not implement integration foundation during the active WMS Stage 16 security-hardening roadmap.

**Next gate:** Complete standalone product milestones first. When authorized, audit both repositories at their then-current main commits, reconcile this plan with actual POS and WMS source, close open decisions, and obtain explicit approval for an integration implementation roadmap.

**Non-goals of this document:** No shared database, shared tenant identity, automatic cross-tenant access, automatic inventory mutation, supplier marketplace implementation, integration credentials, event bus, webhook endpoint, migration, or production integration behavior.
