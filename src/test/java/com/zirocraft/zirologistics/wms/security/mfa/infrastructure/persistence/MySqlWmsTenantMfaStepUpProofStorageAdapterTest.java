package com.zirocraft.zirologistics.wms.security.mfa.infrastructure.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MySqlWmsTenantMfaStepUpProofStorageAdapterTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final MySqlWmsTenantMfaStepUpProofStorageAdapter adapter =
            new MySqlWmsTenantMfaStepUpProofStorageAdapter(jdbc);

    @AfterEach
    void clearTransactionState() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void acceptsTheMaximumFiveMinuteProofLifetime() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        Instant verifiedAt = Instant.parse("2026-12-06T00:00:00Z");

        assertTrue(adapter.storeProof(new byte[32], 1, 2, 3, 4,
                "WMS_INVENTORY_POST", verifiedAt, verifiedAt.plusSeconds(300)));

        verify(jdbc).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsProofLifetimeLongerThanFiveMinutesBeforePersistence() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        Instant verifiedAt = Instant.parse("2026-12-06T00:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> adapter.storeProof(new byte[32], 1, 2, 3, 4,
                "WMS_INVENTORY_POST", verifiedAt, verifiedAt.plusSeconds(301)));

        verifyNoInteractions(jdbc);
    }
}
