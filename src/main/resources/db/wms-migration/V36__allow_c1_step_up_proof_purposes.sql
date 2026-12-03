-- Additive WMS V34: permit purpose-bound step-up proofs for operational C1 actions.
-- V1-V32 are frozen. Existing proof/challenge rows and lifecycle purposes remain valid.
-- WMS_INVENTORY_RESERVE is intentionally not a separate proof purpose: it is a nested
-- authorization gate inside outbound allocation and picking confirmation. Those outer
-- workflow commands consume their own single proof once in the encompassing transaction.

SET NAMES utf8mb4;
SET time_zone = '+00:00';

ALTER TABLE wms_tenant_mfa_step_up_challenges
    DROP CHECK chk_wms_tenant_mfa_challenge_purpose,
    ADD CONSTRAINT chk_wms_tenant_mfa_challenge_purpose
        CHECK (purpose IN (
            'SINGLE_OPERATOR_ACTIVATION',
            'SINGLE_OPERATOR_DEACTIVATION',
            'SINGLE_OPERATOR_ROLE_SELECTION',
            'TENANT_GOVERNANCE_ROLE_CHANGE',
            'MFA_FACTOR_ENROLLMENT',
            'MFA_FACTOR_REVOCATION',
            'MFA_FACTOR_RECOVERY',
            'WMS_INVENTORY_POST',
            'WMS_OUTBOUND_SHIPMENT_ALLOCATE',
            'WMS_PICKING_CONFIRM',
            'WMS_PUTAWAY_CONFIRM',
            'WMS_REPLENISHMENT_TASK_CONFIRM'
        ));

ALTER TABLE wms_tenant_mfa_step_up_proofs
    DROP CHECK chk_wms_tenant_mfa_proof_purpose,
    ADD CONSTRAINT chk_wms_tenant_mfa_proof_purpose
        CHECK (purpose IN (
            'SINGLE_OPERATOR_ACTIVATION',
            'SINGLE_OPERATOR_DEACTIVATION',
            'SINGLE_OPERATOR_ROLE_SELECTION',
            'TENANT_GOVERNANCE_ROLE_CHANGE',
            'MFA_FACTOR_ENROLLMENT',
            'MFA_FACTOR_REVOCATION',
            'MFA_FACTOR_RECOVERY',
            'WMS_INVENTORY_POST',
            'WMS_OUTBOUND_SHIPMENT_ALLOCATE',
            'WMS_PICKING_CONFIRM',
            'WMS_PUTAWAY_CONFIRM',
            'WMS_REPLENISHMENT_TASK_CONFIRM'
        ));
