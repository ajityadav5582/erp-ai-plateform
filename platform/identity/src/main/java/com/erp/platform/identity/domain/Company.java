package com.erp.platform.identity.domain;

import com.erp.platform.data.lock.OptimisticLock;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder(toBuilder = true)
public class Company extends OptimisticLock<Long> {

    private static final long serialVersionUID = 1L;

    @Column(name = "company_id", nullable = false, unique = true, updatable = false)
    private UUID companyId;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_code", nullable = false, length = 50)
    private String companyCode;

    @Column(name = "company_name", nullable = false, length = 200)
    private String companyName;

    @Column(name = "pan_number", length = 30)
    private String panNumber;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "legal_name", length = 200)
    private String legalName;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "phone", length = 50)
    private String phone;

    @Column(name = "website", length = 200)
    private String website;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "ward_no", length = 20)
    private String wardNo;

    @Column(name = "tole_street", length = 200)
    private String toleStreet;

    @Column(name = "province_id")
    private Short provinceId;

    @Column(name = "district_id")
    private Short districtId;

    @Column(name = "local_level_id")
    private Short localLevelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "company_type", length = 40)
    private CompanyType companyType;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 40)
    private BusinessType businessType = BusinessType.RESTAURANT;

    @Enumerated(EnumType.STRING)
    @Column(name = "fiscal_year_type", length = 20)
    private FiscalYearType fiscalYearType;

    @Column(name = "vat_registered")
    private Boolean vatRegistered;

    /** VAT registration number issued by IRD (separate from PAN). */
    @Column(name = "vat_registration_number", length = 30)
    private String vatRegistrationNumber;

    /** Effective start date of VAT registration. */
    @Column(name = "vat_effective_from")
    private LocalDate vatEffectiveFrom;

    /** Effective end date of VAT registration (null if still active). */
    @Column(name = "vat_effective_to")
    private LocalDate vatEffectiveTo;

    /** Book-closing lock date: invoices dated on or before this date cannot be cancelled. */
    @Column(name = "books_closed_up_to")
    private LocalDate booksClosedUpTo;

    /** Earliest transaction date allowed in accounting books for this company. */
    @Column(name = "books_start_date")
    private LocalDate booksStartDate;

    /** Books lock date: invoices cannot be created or issued on or before this date. */
    @Column(name = "books_lock_date")
    private LocalDate booksLockDate;

    /** Whether this company manufactures or self-releases goods subject to Nepal Excise Duty. */
    @Column(name = "excise_enabled", nullable = false)
    @Builder.Default
    private Boolean exciseEnabled = false;

    /** IRD Excise License Number when excise self-release is enabled. */
    @Column(name = "excise_license_no", length = 80)
    private String exciseLicenseNo;

    /** Stock valuation method (WEIGHTED_AVERAGE or FIFO), locked per fiscal year after first outbound sale/issue. */
    @Column(name = "stock_valuation_method", nullable = false, length = 24)
    @Builder.Default
    private String stockValuationMethod = "WEIGHTED_AVERAGE";

    /** Fiscal year id in which outbound stock movements have locked the stock valuation method. */
    @Column(name = "stock_valuation_locked_fy_id")
    private Long stockValuationLockedFyId;

    /**
     * Authoritative IRD tax scheme for this company. Replaces the legacy
     * {@code vatRegistered} boolean; kept in sync with it during the
     * transition. Nullable for backward compatibility with rows created
     * before V46.
     */
    @Getter(AccessLevel.NONE)
    @Enumerated(EnumType.STRING)
    @Column(name = "tax_scheme", length = 20)
    private TaxScheme taxScheme;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CompanyStatus status;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    @Column(name = "bank_account_name", length = 150)
    private String bankAccountName;

    @Column(name = "bank_account_number", length = 50)
    private String bankAccountNumber;

    @Column(name = "bank_branch", length = 100)
    private String bankBranch;

    @Column(name = "qr_code_url", length = 500)
    private String qrCodeUrl;

    @Column(name = "enabled_modules", nullable = false)
    @Builder.Default
    private String enabledModules = "FINANCE,SALES,PROCUREMENT,POS,INVENTORY,REPORTS,HR";

    // ==================== Domain Methods ====================

    /**
     * Checks if a specific business module (e.g., POS, FINANCE, PROCUREMENT) is enabled for this company.
     */
    public boolean isModuleEnabled(String moduleName) {
        if (this.enabledModules == null || this.enabledModules.isBlank() || moduleName == null) {
            return true;
        }
        return java.util.Arrays.stream(this.enabledModules.split(","))
                .map(String::trim)
                .anyMatch(m -> m.equalsIgnoreCase(moduleName.trim()));
    }

    /**
     * Returns the list of enabled modules for subscription-based modular navigation.
     */
    public java.util.List<String> getEnabledModulesList() {
        if (this.enabledModules == null || this.enabledModules.isBlank()) {
            return java.util.List.of("FINANCE", "SALES", "PROCUREMENT", "POS", "INVENTORY", "REPORTS", "HR");
        }
        return java.util.Arrays.stream(this.enabledModules.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /**
     * Activates the company, making it operational.
     *
     * @throws IllegalStateException if company is already active
     */
    public void activate() {
        if (this.status == CompanyStatus.ACTIVE) {
            throw new IllegalStateException("Company is already active");
        }
        this.status = CompanyStatus.ACTIVE;
    }

    /**
     * Deactivates the company, making it non-operational.
     *
     * @throws IllegalStateException if company is not active
     */
    public void deactivate() {
        if (this.status != CompanyStatus.ACTIVE) {
            throw new IllegalStateException("Only active companies can be deactivated");
        }
        this.status = CompanyStatus.INACTIVE;
    }

    /**
     * Updates the company's contact and branding information.
     *
     * @param legalName the new legal name
     * @param email the new email address
     * @param phone the new phone number
     * @param website the new website URL
     * @param address the new street address
     */
    public void updateDetails(String legalName, String email, String phone, String website, String address) {
        if (legalName != null && !legalName.isBlank()) {
            this.legalName = legalName.trim();
        }
        if (email != null && !email.isBlank()) {
            this.email = email.trim();
        }
        if (phone != null && !phone.isBlank()) {
            this.phone = phone.trim();
        }
        if (website != null && !website.isBlank()) {
            this.website = website.trim();
        }
        if (address != null && !address.isBlank()) {
            this.address = address.trim();
        }
    }

    public void updateCompanyName(String companyName) {
        if (companyName != null && !companyName.isBlank()) {
            this.companyName = companyName.trim();
        }
    }

    public void updatePanNumber(String panNumber) {
        if (panNumber != null && !panNumber.isBlank()) {
            this.panNumber = panNumber.trim();
        }
    }

    public void updateCity(String city) {
        if (city != null && !city.isBlank()) {
            this.city = city.trim();
        }
    }

    public void updateWardNo(String wardNo) {
        if (wardNo != null) {
            this.wardNo = wardNo.trim();
        }
    }

    public void updateToleStreet(String toleStreet) {
        if (toleStreet != null) {
            this.toleStreet = toleStreet.trim();
        }
    }

    public void updateLocation(Short provinceId, Short districtId, Short localLevelId, String wardNo, String toleStreet) {
        if (provinceId != null) {
            this.provinceId = provinceId;
        }
        if (districtId != null) {
            this.districtId = districtId;
        }
        if (localLevelId != null) {
            this.localLevelId = localLevelId;
        }
        if (wardNo != null) {
            this.wardNo = wardNo.trim();
        }
        if (toleStreet != null) {
            this.toleStreet = toleStreet.trim();
        }
    }

    public void updateProvinceId(Short provinceId) {
        this.provinceId = provinceId;
    }

    public void updateDistrictId(Short districtId) {
        this.districtId = districtId;
    }

    public void updateLocalLevelId(Short localLevelId) {
        this.localLevelId = localLevelId;
    }

    public void updateCompanyType(CompanyType companyType) {
        if (companyType != null) {
            this.companyType = companyType;
        }
    }

    public void updateBusinessType(BusinessType businessType) {
        if (businessType != null) {
            this.businessType = businessType;
        }
    }

    public void updateFiscalYearType(FiscalYearType fiscalYearType) {
        if (fiscalYearType != null) {
            this.fiscalYearType = fiscalYearType;
        }
    }

    public void updateVatRegistered(Boolean vatRegistered) {
        if (vatRegistered != null) {
            this.vatRegistered = vatRegistered;
            // Keep the authoritative tax scheme in sync during transition.
            this.taxScheme = vatRegistered ? TaxScheme.VAT_REGISTERED : TaxScheme.PAN_ONLY;
        }
    }

    public void updateVatRegistration(String vatRegistrationNumber, LocalDate effectiveFrom, LocalDate effectiveTo) {
        if (vatRegistrationNumber != null) {
            this.vatRegistrationNumber = vatRegistrationNumber.trim();
        }
        if (effectiveFrom != null) {
            this.vatEffectiveFrom = effectiveFrom;
        }
        if (effectiveTo != null) {
            this.vatEffectiveTo = effectiveTo;
        }
    }

    public void updateBooksClosedUpTo(LocalDate booksClosedUpTo) {
        this.booksClosedUpTo = booksClosedUpTo;
        this.booksLockDate = booksClosedUpTo;
    }

    public void updateBooksStartDate(LocalDate booksStartDate) {
        this.booksStartDate = booksStartDate;
    }

    public void updateBooksLockDate(LocalDate booksLockDate) {
        this.booksLockDate = booksLockDate;
        this.booksClosedUpTo = booksLockDate;
    }

    public void updateExciseSettings(Boolean exciseEnabled, String exciseLicenseNo) {
        if (exciseEnabled != null) {
            this.exciseEnabled = exciseEnabled;
        }
        if (Boolean.FALSE.equals(this.exciseEnabled)) {
            this.exciseLicenseNo = null;
        } else if (exciseLicenseNo != null) {
            String trimmed = exciseLicenseNo.trim();
            this.exciseLicenseNo = trimmed.isEmpty() ? null : trimmed;
        }
    }

    public boolean isExciseSelfReleaseEnabled() {
        return Boolean.TRUE.equals(this.exciseEnabled);
    }

    public String getEffectiveStockValuationMethod() {
        if (this.stockValuationMethod == null || this.stockValuationMethod.isBlank()) {
            return "WEIGHTED_AVERAGE";
        }
        return this.stockValuationMethod.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public void updateStockValuationMethod(String method) {
        if (method == null || method.isBlank()) {
            return;
        }
        String normalized = method.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"WEIGHTED_AVERAGE".equals(normalized) && !"FIFO".equals(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid stock valuation method '" + method + "'. Must be WEIGHTED_AVERAGE or FIFO.");
        }
        this.stockValuationMethod = normalized;
    }

    public boolean isStockValuationLockedForFiscalYear(Long activeFiscalYearId) {
        return activeFiscalYearId != null
                && this.stockValuationLockedFyId != null
                && this.stockValuationLockedFyId.equals(activeFiscalYearId);
    }

    public boolean lockStockValuationForFiscalYear(Long fiscalYearId) {
        if (fiscalYearId == null || fiscalYearId <= 0) {
            return false;
        }
        if (this.stockValuationLockedFyId == null || this.stockValuationLockedFyId < fiscalYearId) {
            this.stockValuationLockedFyId = fiscalYearId;
            return true;
        }
        return false;
    }

    public void updateBankDetails(String bankName, String bankAccountName, String bankAccountNumber, String bankBranch, String qrCodeUrl) {
        if (bankName != null) {
            this.bankName = bankName.isBlank() ? null : bankName.trim();
        }
        if (bankAccountName != null) {
            this.bankAccountName = bankAccountName.isBlank() ? null : bankAccountName.trim();
        }
        if (bankAccountNumber != null) {
            this.bankAccountNumber = bankAccountNumber.isBlank() ? null : bankAccountNumber.trim();
        }
        if (bankBranch != null) {
            this.bankBranch = bankBranch.isBlank() ? null : bankBranch.trim();
        }
        if (qrCodeUrl != null) {
            this.qrCodeUrl = qrCodeUrl.isBlank() ? null : qrCodeUrl.trim();
        }
    }

    public void updateTaxScheme(TaxScheme taxScheme) {
        if (taxScheme != null) {
            this.taxScheme = taxScheme;
            this.vatRegistered = taxScheme.isVatApplicable();
        }
    }

    /**
     * Authoritative IRD tax scheme. Falls back to the legacy {@code vatRegistered}
     * boolean for rows created before V46 (where {@code tax_scheme} is null).
     */
    public TaxScheme getTaxScheme() {
        if (this.taxScheme != null) {
            return this.taxScheme;
        }
        return Boolean.TRUE.equals(this.vatRegistered)
                ? TaxScheme.VAT_REGISTERED
                : TaxScheme.PAN_ONLY;
    }

    /**
     * Derived convenience accessor. Prefer {@link #getTaxScheme()} in new code.
     */
    public boolean isVatRegistered() {
        return getTaxScheme().isVatApplicable();
    }

    /**
     * Checks whether VAT registration is effective as of the given date.
     */
    public boolean isVatEffectiveAsOf(LocalDate asOf) {
        if (!getTaxScheme().isVatApplicable()) {
            return false;
        }
        LocalDate check = (asOf == null) ? LocalDate.now() : asOf;
        if (vatEffectiveFrom != null && check.isBefore(vatEffectiveFrom)) {
            return false;
        }
        if (vatEffectiveTo != null && check.isAfter(vatEffectiveTo)) {
            return false;
        }
        return true;
    }

    // ==================== Factory Methods ====================

    /**
     * Creates a new Company instance.
     *
     * <p>Business Rules:
     * <ul>
     *   <li>tenantId must not be null</li>
     *   <li>companyCode must not be blank</li>
     *   <li>companyName must not be blank</li>
     *   <li>status defaults to ACTIVE</li>
     * </ul>
     *
     * @param tenantId the tenant this company belongs to
     * @param companyCode the unique company code within the tenant
     * @param companyName the unique company name within the tenant
     * @return a new Company instance
     * @throws IllegalArgumentException if any required field is invalid
     */
    public static Company create(Long tenantId, String companyCode, String companyName) {
        validateTenantId(tenantId);
        validateCompanyCode(companyCode);
        validateCompanyName(companyName);

        return Company.builder()
                .companyId(UUID.randomUUID())
                .tenantId(tenantId)
                .companyCode(companyCode.trim().toUpperCase())
                .companyName(companyName.trim())
                .businessType(BusinessType.RESTAURANT)
                .status(CompanyStatus.ACTIVE)
                .build();
    }

    public static Company create(Long tenantId, String companyCode, String companyName,
                                 String panNumber, String city, String phone, String email,
                                 CompanyType companyType, BusinessType businessType,
                                 FiscalYearType fiscalYearType, boolean vatRegistered) {
        Company company = create(tenantId, companyCode, companyName);
        company.panNumber = panNumber == null ? null : panNumber.trim();
        company.city = city == null ? null : city.trim();
        company.phone = phone == null ? null : phone.trim();
        company.email = email == null ? null : email.trim();
        company.companyType = companyType;
        company.businessType = businessType == null ? BusinessType.RESTAURANT : businessType;
        company.fiscalYearType = fiscalYearType;
        company.vatRegistered = vatRegistered;
        return company;
    }

    /**
     * Backwards-compatible overload that defaults {@link BusinessType} to {@link BusinessType#RESTAURANT}.
     */
    public static Company create(Long tenantId, String companyCode, String companyName,
                                 String panNumber, String city, String phone, String email,
                                 CompanyType companyType, FiscalYearType fiscalYearType,
                                 boolean vatRegistered) {
        return create(tenantId, companyCode, companyName, panNumber, city, phone, email,
                companyType, BusinessType.RESTAURANT, fiscalYearType, vatRegistered);
    }

    // ==================== Validation Methods ====================

    private static void validateTenantId(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new IllegalArgumentException("Tenant ID must be a positive number");
        }
    }

    private static void validateCompanyCode(String companyCode) {
        if (companyCode == null || companyCode.isBlank()) {
            throw new IllegalArgumentException("Company code must not be blank");
        }
        if (companyCode.length() > 50) {
            throw new IllegalArgumentException("Company code must not exceed 50 characters");
        }
    }

    private static void validateCompanyName(String companyName) {
        if (companyName == null || companyName.isBlank()) {
            throw new IllegalArgumentException("Company name must not be blank");
        }
        if (companyName.length() > 200) {
            throw new IllegalArgumentException("Company name must not exceed 200 characters");
        }
    }
}
