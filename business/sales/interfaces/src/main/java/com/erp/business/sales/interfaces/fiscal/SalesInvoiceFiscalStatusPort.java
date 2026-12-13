package com.erp.business.sales.interfaces.fiscal;

import java.time.Instant;
import java.util.Optional;

/**
 * Contract for updating IRD/CBMS synchronization status on Sales invoices
 * without executing cross-module native SQL updates.
 */
public interface SalesInvoiceFiscalStatusPort {

    /**
     * Marks the sales invoice as CBMS-synced and resets retry count to 0.
     *
     * @return the linked POS transaction id, if this invoice originated from POS
     */
    Optional<Long> markCbmsSynced(Long salesInvoiceId, Instant syncTime);

    /**
     * Increments retry count after a failed CBMS push on the sales invoice.
     *
     * @return the linked POS transaction id, if this invoice originated from POS
     */
    Optional<Long> recordCbmsSyncFailure(Long salesInvoiceId);
}
