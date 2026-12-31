package com.erp.business.finance.application.cheque;

import com.erp.business.finance.application.cheque.ChequePrintDtos.ChequePrintTemplateResponse;
import com.erp.business.finance.application.cheque.ChequePrintDtos.SaveChequeTemplateRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ChequePrintService {

    List<ChequePrintTemplateResponse> listTemplates(Long tenantId, Long companyId);

    ChequePrintTemplateResponse createTemplate(Long tenantId, Long companyId, SaveChequeTemplateRequest request, String actor);

    ChequePrintTemplateResponse updateTemplate(Long tenantId, Long companyId, Long templateId, SaveChequeTemplateRequest request, String actor);

    ChequePrintTemplateResponse setDefaultTemplate(Long tenantId, Long companyId, Long templateId, String actor);

    byte[] printPdcChequePdf(
            Long tenantId,
            Long companyId,
            Long pdcId,
            Long templateId,
            Boolean acPayee,
            String payeeOverride,
            String actor
    );

    byte[] generatePreviewPdf(
            Long tenantId,
            Long companyId,
            Long templateId,
            String payee,
            BigDecimal amount,
            LocalDate date,
            Boolean acPayee
    );
}
