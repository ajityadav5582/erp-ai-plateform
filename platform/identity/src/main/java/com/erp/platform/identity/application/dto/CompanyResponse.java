package com.erp.platform.identity.application.dto;

import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyStatus;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;

public record CompanyResponse(
        Long id,
        String companyCode,
        String companyName,
        String panNumber,
        String city,
        String legalName,
        String phone,
        String email,
        String website,
        String address,
        CompanyType companyType,
        BusinessType businessType,
        FiscalYearType fiscalYearType,
        Boolean vatRegistered,
        String vatRegistrationNumber,
        java.time.LocalDate vatEffectiveFrom,
        java.time.LocalDate vatEffectiveTo,
        String wardNo,
        String toleStreet,
        Short provinceId,
        Short districtId,
        Short localLevelId,
        String bankName,
        String bankAccountName,
        String bankAccountNumber,
        String bankBranch,
        String qrCodeUrl,
        java.time.LocalDate booksClosedUpTo,
        java.time.LocalDate booksStartDate,
        java.time.LocalDate booksLockDate,
        java.util.List<String> enabledModules,
        CompanyStatus status
) {
    public CompanyResponse(
            Long id,
            String companyCode,
            String companyName,
            String panNumber,
            String city,
            String legalName,
            String phone,
            String email,
            String website,
            String address,
            CompanyType companyType,
            BusinessType businessType,
            FiscalYearType fiscalYearType,
            Boolean vatRegistered,
            String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom,
            java.time.LocalDate vatEffectiveTo,
            String wardNo,
            String toleStreet,
            Short provinceId,
            Short districtId,
            Short localLevelId,
            String bankName,
            String bankAccountName,
            String bankAccountNumber,
            String bankBranch,
            String qrCodeUrl,
            java.time.LocalDate booksClosedUpTo,
            java.util.List<String> enabledModules,
            CompanyStatus status
    ) {
        this(
                id, companyCode, companyName, panNumber, city, legalName, phone, email,
                website, address, companyType, businessType, fiscalYearType, vatRegistered,
                vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo, wardNo, toleStreet,
                provinceId, districtId, localLevelId, bankName, bankAccountName,
                bankAccountNumber, bankBranch, qrCodeUrl, booksClosedUpTo, null, null, enabledModules, status
        );
    }
    public CompanyResponse(
            Long id,
            String companyCode,
            String companyName,
            String panNumber,
            String city,
            String legalName,
            String phone,
            String email,
            String website,
            String address,
            CompanyType companyType,
            BusinessType businessType,
            FiscalYearType fiscalYearType,
            Boolean vatRegistered,
            String vatRegistrationNumber,
            java.time.LocalDate vatEffectiveFrom,
            java.time.LocalDate vatEffectiveTo,
            String wardNo,
            String toleStreet,
            Short provinceId,
            Short districtId,
            Short localLevelId,
            String bankName,
            String bankAccountName,
            String bankAccountNumber,
            String bankBranch,
            String qrCodeUrl,
            java.util.List<String> enabledModules,
            CompanyStatus status
    ) {
        this(
                id, companyCode, companyName, panNumber, city, legalName, phone, email,
                website, address, companyType, businessType, fiscalYearType, vatRegistered,
                vatRegistrationNumber, vatEffectiveFrom, vatEffectiveTo, wardNo, toleStreet,
                provinceId, districtId, localLevelId, bankName, bankAccountName,
                bankAccountNumber, bankBranch, qrCodeUrl, null, null, null, enabledModules, status
        );
    }

    public static CompanyResponse from(Company company) {
        return new CompanyResponse(
                company.getId(),
                company.getCompanyCode(),
                company.getCompanyName(),
                company.getPanNumber(),
                company.getCity(),
                company.getLegalName(),
                company.getPhone(),
                company.getEmail(),
                company.getWebsite(),
                company.getAddress(),
                company.getCompanyType(),
                company.getBusinessType(),
                company.getFiscalYearType(),
                company.getVatRegistered(),
                company.getVatRegistrationNumber(),
                company.getVatEffectiveFrom(),
                company.getVatEffectiveTo(),
                company.getWardNo(),
                company.getToleStreet(),
                company.getProvinceId(),
                company.getDistrictId(),
                company.getLocalLevelId(),
                company.getBankName(),
                company.getBankAccountName(),
                company.getBankAccountNumber(),
                company.getBankBranch(),
                company.getQrCodeUrl(),
                company.getBooksClosedUpTo(),
                company.getBooksStartDate(),
                company.getBooksLockDate(),
                company.getEnabledModulesList(),
                company.getStatus()
        );
    }
}
