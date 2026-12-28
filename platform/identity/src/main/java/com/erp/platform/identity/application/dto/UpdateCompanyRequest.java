package com.erp.platform.identity.application.dto;

import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCompanyRequest(
        @Size(max = 200) String companyName,
        @Pattern(regexp = "^[0-9]{9}$", message = "Nepal PAN must be exactly 9 digits")
        @Size(max = 30) String panNumber,
        @Size(max = 100) String city,
        @Size(max = 50) String phone,
        @Email @Size(max = 255) String email,
        @Size(max = 200) String legalName,
        @Size(max = 200) String website,
        @Size(max = 500) String address,
        @Size(max = 20) String wardNo,
        @Size(max = 200) String toleStreet,
        Short provinceId,
        Short districtId,
        Short localLevelId,
        CompanyType companyType,
        BusinessType businessType,
        FiscalYearType fiscalYearType,
        Boolean vatRegistered,
        @Size(max = 30) String vatRegistrationNumber,
        java.time.LocalDate vatEffectiveFrom,
        java.time.LocalDate vatEffectiveTo,
        @Size(max = 100) String bankName,
        @Size(max = 150) String bankAccountName,
        @Size(max = 50) String bankAccountNumber,
        @Size(max = 100) String bankBranch,
        @Size(max = 500) String qrCodeUrl,
        java.time.LocalDate booksClosedUpTo,
        java.time.LocalDate booksStartDate,
        java.time.LocalDate booksLockDate,
        Boolean clearBooksStartDate,
        Boolean clearBooksLockDate,
        Boolean exciseEnabled,
        @Size(max = 80) String exciseLicenseNo,
        @Size(max = 24) String stockValuationMethod
) {
    public UpdateCompanyRequest(
            String companyName, String panNumber, String city, String phone, String email,
            String legalName, String website, String address, String wardNo, String toleStreet,
            Short provinceId, Short districtId, Short localLevelId,
            CompanyType companyType, BusinessType businessType, FiscalYearType fiscalYearType,
            Boolean vatRegistered, String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom, java.time.LocalDate vatEffectiveTo,
            String bankName, String bankAccountName, String bankAccountNumber,
            String bankBranch, String qrCodeUrl, java.time.LocalDate booksClosedUpTo,
            java.time.LocalDate booksStartDate, java.time.LocalDate booksLockDate,
            Boolean clearBooksStartDate, Boolean clearBooksLockDate,
            Boolean exciseEnabled, String exciseLicenseNo
    ) {
        this(companyName, panNumber, city, phone, email, legalName, website, address, wardNo, toleStreet,
             provinceId, districtId, localLevelId, companyType, businessType, fiscalYearType,
             vatRegistered, vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo,
             bankName, bankAccountName, bankAccountNumber, bankBranch, qrCodeUrl, booksClosedUpTo,
             booksStartDate, booksLockDate, clearBooksStartDate, clearBooksLockDate,
             exciseEnabled, exciseLicenseNo, null);
    }

    public UpdateCompanyRequest(
            String companyName, String panNumber, String city, String phone, String email,
            String legalName, String website, String address, String wardNo, String toleStreet,
            Short provinceId, Short districtId, Short localLevelId,
            CompanyType companyType, BusinessType businessType, FiscalYearType fiscalYearType,
            Boolean vatRegistered, String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom, java.time.LocalDate vatEffectiveTo,
            String bankName, String bankAccountName, String bankAccountNumber,
            String bankBranch, String qrCodeUrl, java.time.LocalDate booksClosedUpTo,
            java.time.LocalDate booksStartDate, java.time.LocalDate booksLockDate,
            Boolean clearBooksStartDate, Boolean clearBooksLockDate
    ) {
        this(companyName, panNumber, city, phone, email, legalName, website, address, wardNo, toleStreet,
             provinceId, districtId, localLevelId, companyType, businessType, fiscalYearType,
             vatRegistered, vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo,
             bankName, bankAccountName, bankAccountNumber, bankBranch, qrCodeUrl, booksClosedUpTo,
             booksStartDate, booksLockDate, clearBooksStartDate, clearBooksLockDate, null, null, null);
    }

    public UpdateCompanyRequest(
            String companyName, String panNumber, String city, String phone, String email,
            String legalName, String website, String address, String wardNo, String toleStreet,
            Short provinceId, Short districtId, Short localLevelId,
            CompanyType companyType, BusinessType businessType, FiscalYearType fiscalYearType,
            Boolean vatRegistered, String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom, java.time.LocalDate vatEffectiveTo,
            String bankName, String bankAccountName, String bankAccountNumber,
            String bankBranch, String qrCodeUrl, java.time.LocalDate booksClosedUpTo
    ) {
        this(companyName, panNumber, city, phone, email, legalName, website, address, wardNo, toleStreet,
             provinceId, districtId, localLevelId, companyType, businessType, fiscalYearType,
             vatRegistered, vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo,
             bankName, bankAccountName, bankAccountNumber, bankBranch, qrCodeUrl, booksClosedUpTo,
             null, null, null, null, null, null, null);
    }

    public UpdateCompanyRequest(
            String companyName, String panNumber, String city, String phone, String email,
            String legalName, String website, String address, String wardNo, String toleStreet,
            Short provinceId, Short districtId, Short localLevelId,
            CompanyType companyType, BusinessType businessType, FiscalYearType fiscalYearType,
            Boolean vatRegistered, String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom, java.time.LocalDate vatEffectiveTo,
            String bankName, String bankAccountName, String bankAccountNumber,
            String bankBranch, String qrCodeUrl
    ) {
        this(companyName, panNumber, city, phone, email, legalName, website, address, wardNo, toleStreet,
             provinceId, districtId, localLevelId, companyType, businessType, fiscalYearType,
             vatRegistered, vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo,
             bankName, bankAccountName, bankAccountNumber, bankBranch, qrCodeUrl, null,
             null, null, null, null, null, null, null);
    }

    public UpdateCompanyRequest(
            String companyName, String panNumber, String city, String phone, String email,
            String legalName, String website, String address, String wardNo, String toleStreet,
            Short provinceId, Short districtId, Short localLevelId,
            CompanyType companyType, BusinessType businessType, FiscalYearType fiscalYearType,
            Boolean vatRegistered, String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom, java.time.LocalDate vatEffectiveTo
    ) {
        this(companyName, panNumber, city, phone, email, legalName, website, address, wardNo, toleStreet,
             provinceId, districtId, localLevelId, companyType, businessType, fiscalYearType,
             vatRegistered, vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo,
             null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
