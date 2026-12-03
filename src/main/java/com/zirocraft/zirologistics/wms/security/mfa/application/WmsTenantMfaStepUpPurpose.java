package com.zirocraft.zirologistics.wms.security.mfa.application;

/**
 * Server-owned purpose identifiers for tenant WMS operational C1 step-up.
 *
 * These values are persisted in V33 challenge/proof purpose constraints.
 * Callers must select a constant from the action service; clients must never
 * submit arbitrary purpose strings.
 */
public enum WmsTenantMfaStepUpPurpose {
    WMS_INVENTORY_POST,
    WMS_OUTBOUND_SHIPMENT_ALLOCATE,
    WMS_PICKING_CONFIRM,
    WMS_PUTAWAY_CONFIRM,
    WMS_REPLENISHMENT_TASK_CONFIRM
}
