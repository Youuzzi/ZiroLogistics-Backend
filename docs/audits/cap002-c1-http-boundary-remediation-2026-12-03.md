# CAP-002 C1 HTTP Boundary Remediation — Direct Posting and Outbound Allocation

**Status:** IN PROGRESS  
**Scope:** HTTP adapter evidence for two remaining C1 action routes  
**Related audit:** `docs/audits/cap002-c1-high-risk-action-method-traces-2026-12-03.md`

## Revalidated gap

The current inventory HTTP boundary suite had anonymous rejection for direct inventory posting but no authenticated route-to-service command mapping or HTTP permission-denial case. The outbound shipment boundary suite likewise had anonymous rejection for allocation but no authenticated forwarding/403 evidence. Existing MySQL integration tests remain the source of truth for persisted permission, tenant isolation, stock reservation, rollback and audit atomicity.

## Remediation

Add focused authenticated MockMvc cases for:

- `POST /api/wms/v1/tenants/current/inventory/postings`: verify the authenticated principal and mapped posting request ID, movement type, warehouse/location/item, quantity and notes reach `WmsInventoryPostingService`.
- `POST /api/wms/v1/tenants/current/outbound-shipments/{shipmentPublicId}/lines/{linePublicId}/allocations`: verify the principal, shipment/line identifiers, location, quantity and serial list reach `WmsOutboundShipmentService`.
- For both routes, verify an application `AccessDeniedException` is mapped to HTTP 403 after the authenticated principal reaches the service.

## Evidence boundary

These tests prove HTTP authentication, request mapping, principal forwarding and adapter error mapping only. They do not prove persisted permission enforcement, tenant A/B SQL isolation, nested reservation permission composition, allocation concurrency, ledger/audit rollback or fresh-MFA enforcement. Those remain covered by their respective service/MySQL tests or open CAP-002 work.

## Verification

Backend CI, CodeQL, OSV and authenticated WMS API DAST must pass before this remediation is considered verified.
