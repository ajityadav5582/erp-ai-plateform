package com.erp.platform.identity.application;

import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Implementation of {@link CompanyInvoiceSettingsService}.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class CompanyInvoiceSettingsServiceImpl implements CompanyInvoiceSettingsService {

    private final CompanyInvoiceSettingsRepository settingsRepository;
    private final CompanyRepository companyRepository;
    private final CurrentTenantProvider currentTenantProvider;

    public CompanyInvoiceSettingsServiceImpl(CompanyInvoiceSettingsRepository settingsRepository,
                                             CompanyRepository companyRepository,
                                             CurrentTenantProvider currentTenantProvider) {
        this.settingsRepository = settingsRepository;
        this.companyRepository = companyRepository;
        this.currentTenantProvider = currentTenantProvider;
    }

    @Override
    public String resolveFormat(CompanyInvoiceSettings settings, String buyerPan,
                                String documentType, BigDecimal totalAmount) {
        String docType = documentType != null ? documentType.toUpperCase() : "";
        boolean hasBuyerPan = buyerPan != null && !buyerPan.isBlank();
        boolean isCreditOrDebitNote = docType.contains("CREDIT") || docType.contains("DEBIT");

        // Nepal IRD override: Credit/Debit Notes and B2B (buyer PAN present)
        // always use Schedule 5.
        if (isCreditOrDebitNote || hasBuyerPan) {
            return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();
        }

        String defaultFormat = settings != null && settings.getDefaultFormat() != null
                ? settings.getDefaultFormat().name()
                : CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();

        // Schedule 6 (abbreviated) only applies for small cash sales below the limit.
        if (CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_6.name().equals(defaultFormat)) {
            BigDecimal limit = settings != null ? settings.getAbbreviatedLimit()
                    : new BigDecimal("10000.00");
            if (totalAmount != null && totalAmount.compareTo(limit) <= 0) {
                return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_6.name();
            }
        }

        return defaultFormat;
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse getSettings(Long tenantId, Long companyId) {
        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> {
                    // Auto-create defaults if none exist.
                    CompanyInvoiceSettings defaults = CompanyInvoiceSettings.create(tenantId, companyId);
                    return settingsRepository.save(defaults);
                });
        return CompanyInvoiceSettingsResponse.from(settings);
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse upsertSettings(Long tenantId, Long companyId,
                                                         UpdateCompanyInvoiceSettingsRequest request) {
        // Verify company exists and belongs to tenant.
        companyRepository.findById(companyId)
                .filter(c -> tenantId.equals(c.getTenantId()))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Company " + companyId + " not found in tenant " + tenantId));

        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyInvoiceSettings.create(tenantId, companyId));

        if (request.defaultFormat() != null) {
            settings.setDefaultFormat(CompanyInvoiceSettings.InvoiceFormat.valueOf(request.defaultFormat()));
        }
        if (request.layoutTemplate() != null) {
            settings.setLayoutTemplate(request.layoutTemplate());
        }
        if (request.primaryColor() != null) {
            settings.setPrimaryColor(request.primaryColor());
        }
        if (request.logoUrl() != null) {
            settings.setLogoUrl(request.logoUrl());
        }
        if (request.footerMessage() != null) {
            settings.setFooterMessage(request.footerMessage());
        }
        if (request.showQrCode() != null) {
            settings.setShowQrCode(request.showQrCode());
        }
        if (request.showAmountWords() != null) {
            settings.setShowAmountWords(request.showAmountWords());
        }
        if (request.abbreviatedLimit() != null) {
            settings.setAbbreviatedLimit(request.abbreviatedLimit());
        }
        if (request.defaultPaperSize() != null) {
            settings.setDefaultPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.defaultPaperSize()));
        }
        if (request.salesPaperSize() != null) {
            settings.setSalesPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.salesPaperSize()));
        }
        if (request.posPaperSize() != null) {
            settings.setPosPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.posPaperSize()));
        }
        if (request.fuelPaperSize() != null) {
            settings.setFuelPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.fuelPaperSize()));
        }
        if (request.autoPrintPos() != null) {
            settings.setAutoPrintPos(request.autoPrintPos());
        }
        settings.touch();

        CompanyInvoiceSettings saved = settingsRepository.save(settings);
        log.info("Company invoice settings updated for companyId={}, tenantId={}, format={}, salesPaper={}, posPaper={}, fuelPaper={}",
                companyId, tenantId, saved.getDefaultFormat(), saved.getSalesPaperSize(),
                saved.getPosPaperSize(), saved.getFuelPaperSize());
        return CompanyInvoiceSettingsResponse.from(saved);
    }
}
