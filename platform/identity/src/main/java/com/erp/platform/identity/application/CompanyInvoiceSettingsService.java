package com.erp.platform.identity.application;

import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.application.dto.UpdateStampSignatureRequest;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;

/**
 * Service for dynamic IRD bill design settings per company.
 */
public interface CompanyInvoiceSettingsService {

    /**
     * Resolve the effective invoice format for a document, applying Nepal IRD
     * override rules:
     * <ul>
     *   <li>Always resolve to {@code SCHEDULE_5} when the document is a Credit
     *       Note or Debit Note, or when the buyer PAN is present.</li>
     *   <li>Resolve to {@code SCHEDULE_6} only when selected and the total
     *       amount is at or below the abbreviated limit.</li>
     *   <li>Otherwise return the company's {@code defaultFormat}.</li>
     * </ul>
     *
     * @param settings the company's invoice settings (may be null)
     * @param buyerPan the buyer PAN, may be null/blank
     * @param documentType the document type, e.g. "TAX_INVOICE", "CREDIT_NOTE", "DEBIT_NOTE"
     * @param totalAmount the document total amount, may be null
     * @return the resolved invoice format
     */
    String resolveFormat(CompanyInvoiceSettings settings, String buyerPan,
                         String documentType, java.math.BigDecimal totalAmount);

    CompanyInvoiceSettingsResponse getSettings(Long tenantId, Long companyId);

    CompanyInvoiceSettingsResponse upsertSettings(Long tenantId, Long companyId,
                                                  UpdateCompanyInvoiceSettingsRequest request);

    CompanyInvoiceSettingsResponse updateStampSignature(Long tenantId, Long companyId,
                                                        UpdateStampSignatureRequest request);

    CompanyInvoiceSettingsResponse deleteStampSignature(Long tenantId, Long companyId,
                                                        String target);
}
