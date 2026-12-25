package com.erpai.integration.ird.port.out;

import com.erpai.integration.ird.domain.CompanyIrdConfig;
import com.erpai.integration.ird.port.FiscalBillCommand;
import com.erpai.integration.ird.port.FiscalCreditNoteCommand;
import com.erpai.integration.ird.port.IrdSyncResult;

public interface IrdFiscalSyncPort {
    IrdSyncResult syncSalesBill(FiscalBillCommand command);
    IrdSyncResult syncCreditNote(FiscalCreditNoteCommand command);

    default IrdSyncResult syncSalesBill(FiscalBillCommand command, CompanyIrdConfig companyConfig) {
        return syncSalesBill(command);
    }

    default IrdSyncResult syncCreditNote(FiscalCreditNoteCommand command, CompanyIrdConfig companyConfig) {
        return syncCreditNote(command);
    }

    boolean verifyConnection(Long tenantId, Long companyId);
}
