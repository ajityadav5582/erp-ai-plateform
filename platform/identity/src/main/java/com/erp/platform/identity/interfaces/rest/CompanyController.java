package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.identity.application.AuthorizationService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.application.dto.UpdateCompanyRequest;
import com.erp.platform.identity.application.security.IdentityPermissions;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyStatus;
import com.erp.platform.identity.domain.RoleConstants;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.pos.PosLockDatePreCheckPort;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/identity/companies")
@RequiredArgsConstructor
@Slf4j
public class CompanyController {

    private final CompanyRepository companyRepository;
    private final CompanyService companyService;
    private final CurrentTenantProvider currentTenantProvider;

    @Autowired(required = false)
    private AuthorizationService authorizationService;

    @Autowired(required = false)
    private CompanyFiscalYearRepository companyFiscalYearRepository;

    @Autowired(required = false)
    private PosLockDatePreCheckPort posLockDatePreCheckPort;

    @GetMapping("/current")
    @RequiresPermission(IdentityPermissions.COMPANY_VIEW)
    public ResponseEntity<CompanyResponse> getCurrentCompany() {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        String requestedCompanyId = RequestContext.getCompanyId();
        if (requestedCompanyId != null && !requestedCompanyId.isBlank()) {
            try {
                Long id = Long.valueOf(requestedCompanyId.trim());
                Company company = companyRepository.findById(id)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
                if (!tenantId.equals(company.getTenantId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Company does not belong to this tenant");
                }
                return ResponseEntity.ok(CompanyResponse.from(company));
            } catch (NumberFormatException ignored) {
            }
        }
        List<Company> companies = companyRepository.findByTenantId(tenantId);
        if (companies.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No company found for this tenant");
        }
        Company resolved = companies.stream()
                .filter(c -> c.getStatus() == CompanyStatus.ACTIVE)
                .findFirst()
                .orElse(companies.get(0));
        return ResponseEntity.ok(CompanyResponse.from(resolved));
    }

    @GetMapping("/{id}")
    @RequiresPermission(IdentityPermissions.COMPANY_VIEW)
    public ResponseEntity<CompanyResponse> getCompany(@PathVariable Long id) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Company company = companyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
        if (!tenantId.equals(company.getTenantId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Company does not belong to this tenant");
        }
        return ResponseEntity.ok(CompanyResponse.from(company));
    }

    @GetMapping
    @RequiresPermission(IdentityPermissions.COMPANY_VIEW)
    public List<CompanyResponse> listCompanies() {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        return companyRepository.findByTenantId(tenantId).stream()
                .map(CompanyResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(IdentityPermissions.COMPANY_CREATE)
    public CompanyResponse createCompany(@Valid @RequestBody CreateCompanyRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        try {
            return companyService.createCompany(tenantId, null, request);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @PutMapping("/{id}")
    @RequiresPermission(IdentityPermissions.COMPANY_UPDATE)
    public ResponseEntity<CompanyResponse> updateCompany(
            @PathVariable Long id, @Valid @RequestBody UpdateCompanyRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Company company = companyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
        if (!tenantId.equals(company.getTenantId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Company does not belong to this tenant");
        }
        if (request.companyName() != null && !request.companyName().isBlank()
                && companyRepository.existsByTenantIdAndCompanyNameIgnoreCase(tenantId, request.companyName().trim())
                && !request.companyName().trim().equalsIgnoreCase(company.getCompanyName())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A company with this name already exists");
        }
        company.updateCompanyName(request.companyName());
        company.updatePanNumber(request.panNumber());
        company.updateCity(request.city());
        company.updateDetails(request.legalName(), request.email(), request.phone(), request.website(), request.address());
        company.updateCompanyType(request.companyType());
        company.updateBusinessType(request.businessType());
        company.updateFiscalYearType(request.fiscalYearType());
        company.updateVatRegistered(request.vatRegistered());
        company.updateVatRegistration(request.vatRegistrationNumber(), request.vatEffectiveFrom(), request.vatEffectiveTo());
        company.updateWardNo(request.wardNo());
        company.updateToleStreet(request.toleStreet());
        company.updateLocation(request.provinceId(), request.districtId(), request.localLevelId(), request.wardNo(), request.toleStreet());
        company.updateBankDetails(request.bankName(), request.bankAccountName(), request.bankAccountNumber(), request.bankBranch(), request.qrCodeUrl());
        LocalDate requestedLockDate = request.booksLockDate() != null
                ? request.booksLockDate()
                : request.booksClosedUpTo();
        boolean lockDateModified = Boolean.TRUE.equals(request.clearBooksLockDate())
                ? (company.getBooksLockDate() != null || company.getBooksClosedUpTo() != null)
                : (requestedLockDate != null && !Objects.equals(requestedLockDate, company.getBooksLockDate()));
        if (lockDateModified && !isAuthorizedAdmin()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only authorized administrators may modify the Books Lock Date.");
        }

        LocalDate nextStartDate = Boolean.TRUE.equals(request.clearBooksStartDate())
                ? null
                : (request.booksStartDate() != null ? request.booksStartDate() : company.getBooksStartDate());
        LocalDate nextLockDate = Boolean.TRUE.equals(request.clearBooksLockDate())
                ? null
                : (requestedLockDate != null ? requestedLockDate : company.getBooksLockDate());

        if (nextStartDate != null && nextLockDate != null && nextLockDate.isBefore(nextStartDate)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Books Lock Date (" + nextLockDate + ") cannot be earlier than Books Start Date (" + nextStartDate + ").");
        }

        boolean advancingLockDate = !Boolean.TRUE.equals(request.clearBooksLockDate())
                && requestedLockDate != null
                && (company.getBooksLockDate() == null || nextLockDate.isAfter(company.getBooksLockDate()));
        if (advancingLockDate && posLockDatePreCheckPort != null) {
            long blockingJobs = posLockDatePreCheckPort.countBlockingJobsUpToDate(tenantId, company.getId(), nextLockDate);
            if (blockingJobs > 0) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Cannot advance Books Lock Date to " + nextLockDate + ": " + blockingJobs
                                + " POS integration job(s) are still PENDING or FAILED on or before this date. Resolve or retry them first.");
            }
        }

        if (Boolean.TRUE.equals(request.clearBooksStartDate()) || request.booksStartDate() != null) {
            company.updateBooksStartDate(nextStartDate);
        }
        if (Boolean.TRUE.equals(request.clearBooksLockDate()) || requestedLockDate != null) {
            company.updateBooksLockDate(nextLockDate);
        }
        company.updateExciseSettings(request.exciseEnabled(), request.exciseLicenseNo());

        if (request.stockValuationMethod() != null && !request.stockValuationMethod().isBlank()) {
            String requestedMethod = request.stockValuationMethod().trim().toUpperCase(java.util.Locale.ROOT);
            if (!"WEIGHTED_AVERAGE".equals(requestedMethod) && !"FIFO".equals(requestedMethod)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid stock valuation method '" + request.stockValuationMethod() + "'. Must be WEIGHTED_AVERAGE or FIFO.");
            }
            if (!requestedMethod.equals(company.getEffectiveStockValuationMethod())) {
                Long activeFyId = resolveActiveFiscalYearId(tenantId, company.getId());
                if (company.isStockValuationLockedForFiscalYear(activeFyId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Stock valuation method cannot be changed mid-year (Income Tax Act Section 15) because outbound sales/issues have already been posted in the active fiscal year. It can be changed on 1 Shrawan of the next fiscal year before the first sale.");
                }
                company.updateStockValuationMethod(requestedMethod);
            }
        }

        Company saved = companyRepository.save(company);
        log.info("COMPLIANCE AUDIT: Company settings updated for companyId={}, tenantId={}, panNumber={}, vatRegNumber={}, bank={}, booksStartDate={}, booksLockDate={}, exciseEnabled={}, exciseLicenseNo={}, stockValuationMethod={}",
                saved.getId(), tenantId, saved.getPanNumber(), saved.getVatRegistrationNumber(), saved.getBankName(),
                saved.getBooksStartDate(), saved.getBooksLockDate(), saved.getExciseEnabled(), saved.getExciseLicenseNo(),
                saved.getEffectiveStockValuationMethod());
        return ResponseEntity.ok(CompanyResponse.from(saved));
    }

    private Long resolveActiveFiscalYearId(Long tenantId, Long companyId) {
        String headerFy = RequestContext.getFiscalYearId();
        if (headerFy != null && !headerFy.isBlank()) {
            try {
                long parsed = Long.parseLong(headerFy.trim());
                if (parsed > 0) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (companyFiscalYearRepository != null) {
            List<CompanyFiscalYear> years = companyFiscalYearRepository
                    .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            return years.stream()
                    .filter(CompanyFiscalYear::isActive)
                    .map(CompanyFiscalYear::getId)
                    .findFirst()
                    .orElseGet(() -> years.isEmpty() ? null : years.get(0).getId());
        }
        return null;
    }

    private boolean isAuthorizedAdmin() {
        if (authorizationService != null) {
            return authorizationService.isAnyAdmin();
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        if (auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user.hasAnyRole(
                    RoleConstants.SUPER_ADMIN,
                    RoleConstants.OWNER,
                    RoleConstants.TENANT_ADMIN,
                    RoleConstants.ADMIN);
        }
        return false;
    }
}
