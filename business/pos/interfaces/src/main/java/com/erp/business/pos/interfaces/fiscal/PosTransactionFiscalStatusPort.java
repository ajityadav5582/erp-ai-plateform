package com.erp.business.pos.interfaces.fiscal;

import java.time.Instant;

/**
 * Contract for updating IRD/CBMS synchronization status on POS transactions
 * without executing cross-module native SQL updates.
 */
public interface PosTransactionFiscalStatusPort {

    /** Marks the POS transaction as successfully synchronized with CBMS. */
    void markCbmsSynced(Long posTransactionId, Instant syncTime);

    /** Records a CBMS synchronization failure on the POS transaction. */
    void recordCbmsSyncFailure(Long posTransactionId);
}
