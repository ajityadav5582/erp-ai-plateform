package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.PartyOptionDto;

import java.math.BigDecimal;
import java.util.List;

public interface IrdAuditReportService {

    OneLakhPartiesResponse getOneLakhParties(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            BigDecimal threshold,
            String partyTypeFilter,
            Long branchId
    );

    Annexure13Response getAnnexure13(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long branchId
    );

    BalanceConfirmationResponse getBalanceConfirmation(
            Long tenantId,
            Long companyId,
            String partyType,
            Long partyId,
            Long fiscalYearId,
            Long branchId
    );

    List<BalanceConfirmationResponse> getBulkBalanceConfirmations(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            String partyTypeFilter,
            Long branchId
    );

    List<PartyOptionDto> listParties(
            Long tenantId,
            Long companyId,
            String partyTypeFilter
    );
}
