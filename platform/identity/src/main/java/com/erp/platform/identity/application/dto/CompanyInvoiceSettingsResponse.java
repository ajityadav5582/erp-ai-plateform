package com.erp.platform.identity.application.dto;

import com.erp.platform.identity.domain.CompanyInvoiceSettings;

import java.math.BigDecimal;
import java.time.Instant;

public record CompanyInvoiceSettingsResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String defaultFormat,
        String layoutTemplate,
        String primaryColor,
        String logoUrl,
        String footerMessage,
        Boolean showQrCode,
        Boolean showAmountWords,
        BigDecimal abbreviatedLimit,
        Instant updatedAt
) {
    public static CompanyInvoiceSettingsResponse from(CompanyInvoiceSettings settings) {
        return new CompanyInvoiceSettingsResponse(
                settings.getId(),
                settings.getTenantId(),
                settings.getCompanyId(),
                settings.getDefaultFormat() != null ? settings.getDefaultFormat().name() : null,
                settings.getLayoutTemplate(),
                settings.getPrimaryColor(),
                settings.getLogoUrl(),
                settings.getFooterMessage(),
        settings.isShowQrCode(),
        settings.isShowAmountWords(),
                settings.getAbbreviatedLimit(),
                settings.getUpdatedAt()
        );
    }
}
