package com.erp.business.sales.invoice.mapper;

import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.platform.identity.application.CompanyInvoiceSettingsService;
import com.erp.platform.identity.application.CompanyInvoiceSettingsServiceImpl;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.domain.District;
import com.erp.platform.identity.domain.LocalLevel;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.DistrictRepository;
import com.erp.platform.identity.infrastructure.persistence.LocalLevelRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared Nepal IRD print-view helpers for Sales Invoices and Credit Notes:
 * resolves company identity/address and authoritative Schedule 5 / 5kha / 6 format.
 */
public final class SalesPrintSupport {

    private SalesPrintSupport() {
    }

    public static String resolveSellerName(Company company) {
        if (company == null) {
            return "";
        }
        if (company.getLegalName() != null && !company.getLegalName().isBlank()) {
            return company.getLegalName();
        }
        return company.getCompanyName() != null ? company.getCompanyName() : "";
    }

    public static String resolveCompanyAddress(Company company,
                                               DistrictRepository districtRepository,
                                               LocalLevelRepository localLevelRepository) {
        if (company == null) {
            return "";
        }
        String localLevelName = null;
        if (localLevelRepository != null && company.getLocalLevelId() != null) {
            localLevelName = localLevelRepository.findById(company.getLocalLevelId())
                    .map(LocalLevel::getName)
                    .orElse(null);
        }
        String districtName = null;
        if (districtRepository != null && company.getDistrictId() != null) {
            districtName = districtRepository.findById(company.getDistrictId())
                    .map(District::getName)
                    .orElse(null);
        }

        List<String> parts = new ArrayList<>();
        if (company.getAddress() != null && !company.getAddress().isBlank()) {
            parts.add(company.getAddress().trim());
        } else {
            if (company.getToleStreet() != null && !company.getToleStreet().isBlank()) {
                parts.add(company.getToleStreet().trim());
            }
            if (company.getWardNo() != null && !company.getWardNo().isBlank()) {
                String ward = company.getWardNo().trim();
                parts.add(ward.toLowerCase(Locale.ROOT).startsWith("ward") ? ward : "Ward " + ward);
            }
        }

        String municipalityOrCity = (localLevelName != null && !localLevelName.isBlank())
                ? localLevelName.trim()
                : (company.getCity() != null && !company.getCity().isBlank() ? company.getCity().trim() : null);

        String existingLower = String.join(", ", parts).toLowerCase(Locale.ROOT);
        if (municipalityOrCity != null && !existingLower.contains(municipalityOrCity.toLowerCase(Locale.ROOT))) {
            parts.add(municipalityOrCity);
            existingLower = String.join(", ", parts).toLowerCase(Locale.ROOT);
        }
        if (districtName != null && !districtName.isBlank()
                && !existingLower.contains(districtName.toLowerCase(Locale.ROOT))) {
            parts.add(districtName.trim());
        }
        return String.join(", ", parts);
    }

    public static String resolveBillFormat(Long tenantId,
                                           Long companyId,
                                           String buyerPan,
                                           String documentType,
                                           BigDecimal totalAmount,
                                           CompanyInvoiceSettingsService settingsService,
                                           CompanyInvoiceSettingsRepository settingsRepository) {
        CompanyInvoiceSettings settings = null;
        if (settingsRepository != null && tenantId != null && companyId != null) {
            settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId).orElse(null);
        }
        if (settingsService != null) {
            return settingsService.resolveFormat(settings, buyerPan, documentType, totalAmount);
        }
        return CompanyInvoiceSettingsServiceImpl.resolveEffectiveFormat(settings, buyerPan, documentType, totalAmount);
    }

    /**
     * Attaches configured stamp & signature metadata to printable views ONLY when
     * the document is issued (never on DRAFT or CANCELLED documents).
     */
    public static TaxInvoiceView applyStampAndSignature(TaxInvoiceView view,
                                                        Long tenantId,
                                                        Long companyId,
                                                        CompanyInvoiceSettingsRepository settingsRepository) {
        if (view == null) {
            return null;
        }
        if (view.status() == SalesInvoiceStatus.DRAFT || view.status() == SalesInvoiceStatus.CANCELLED) {
            return view.withStampAndSignature(null, null, "MEDIUM", false, false, false);
        }
        if (settingsRepository == null || tenantId == null || companyId == null) {
            return view;
        }
        CompanyInvoiceSettings settings = settingsRepository
                .findByTenantIdAndCompanyId(tenantId, companyId)
                .orElse(null);
        if (settings == null) {
            return view;
        }
        String size = settings.getStampSignatureSize() != null
                ? settings.getStampSignatureSize().name()
                : "MEDIUM";
        return view.withStampAndSignature(
                settings.getStampImageUrl(),
                settings.getSignatureImageUrl(),
                size,
                settings.isStampOnInvoices(),
                settings.isStampOnReceipts(),
                settings.isStampOnNotes()
        );
    }
}
