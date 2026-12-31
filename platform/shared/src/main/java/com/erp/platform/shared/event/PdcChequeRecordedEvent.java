package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Emitted when a Post-Dated Cheque (PDC) is recorded from Customer Receipt or Supplier Payment
 * so Finance registers the PDC and posts the holding Journal Voucher (PDC Receivable / PDC Payable).
 */
public record PdcChequeRecordedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        String direction,
        String sourceType,
        Long sourceId,
        String sourceNumber,
        String partyType,
        Long partyId,
        String partyName,
        String chequeNumber,
        LocalDate chequeDate,
        String drawerBankName,
        String depositBankAccountId,
        BigDecimal amount,
        BigDecimal unallocatedAdvanceAmount,
        LocalDate recordDate,
        String actor
) {
}
