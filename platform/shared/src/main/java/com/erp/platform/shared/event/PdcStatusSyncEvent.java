package com.erp.platform.shared.event;

import java.time.LocalDate;

/**
 * Emitted by Finance PDC Register when a source-linked PDC changes state (DEPOSITED, CLEARED, BOUNCED, CANCELLED)
 * so Sales (CustomerReceipt) or Procurement (SupplierPayment) synchronizes document status without cross-module JPA coupling.
 */
public record PdcStatusSyncEvent(
        Long tenantId,
        Long companyId,
        String sourceType,
        Long sourceId,
        String targetStatus,
        LocalDate actionDate,
        String reason,
        String actor
) {
}
