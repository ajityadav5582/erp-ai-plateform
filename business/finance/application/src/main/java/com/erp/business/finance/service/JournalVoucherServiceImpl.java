package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.CreateJournalVoucherRequest;
import com.erp.business.finance.dto.JournalVoucherLineRequest;
import com.erp.business.finance.dto.JournalVoucherLineResponse;
import com.erp.business.finance.dto.JournalVoucherResponse;
import com.erp.business.finance.dto.ReverseVoucherRequest;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class JournalVoucherServiceImpl implements JournalVoucherService {

    private final JournalVoucherRepository voucherRepository;
    private final AccountRepository accountRepository;
    private final DocumentNumberService documentNumberService;
    private final CompanyFiscalYearRepository fiscalYearRepository;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public JournalVoucherResponse createVoucher(Long tenantId, Long companyId, CreateJournalVoucherRequest request, String actor) {
        if (request.lines() == null || request.lines().size() < 2) {
            throw new ValidationException("At least two lines are required for a double-entry voucher");
        }

        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : request.branchId();

        LocalDate voucherDate = request.voucherDate() != null ? request.voucherDate() : LocalDate.now();
        validateFiscalYearNotLocked(tenantId, companyId, voucherDate, request.fiscalYearId());

        Long resolvedFiscalYearId = resolveFiscalYearId(tenantId, companyId, voucherDate, request.fiscalYearId());
        String periodKey = resolveFiscalPeriodKey(tenantId, companyId, voucherDate, resolvedFiscalYearId);
        String prefix = getPrefixForType(request.voucherType());

        String voucherNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, prefix + "-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                request.voucherType(), voucherDate,
                resolvedFiscalYearId, branchId,
                request.narration(),
                request.sourceModule() != null ? request.sourceModule() : "MANUAL",
                request.resolveSourceReference()
        );

        // Fetch accounts in batch
        List<Long> accountIds = request.lines().stream()
                .map(JournalVoucherLineRequest::accountId)
                .distinct()
                .toList();

        Map<Long, Account> accountMap = accountRepository.findAllById(accountIds).stream()
                .filter(a -> a.getTenantId().equals(tenantId) && a.getCompanyId().equals(companyId))
                .collect(Collectors.toMap(Account::getId, Function.identity()));

        int lineNumber = 1;
        for (JournalVoucherLineRequest lineReq : request.lines()) {
            Account account = accountMap.get(lineReq.accountId());
            if (account == null) {
                throw new ResourceNotFoundException("Account " + lineReq.accountId() + " not found");
            }
            if (!Boolean.TRUE.equals(account.getIsActive())) {
                throw new ValidationException("Cannot post to inactive account " + account.getCode() + " - " + account.getName() + " (निष्क्रिय खातामा प्रविष्टि गर्न मिल्दैन)");
            }

            if (lineReq.debitAmount() != null && lineReq.debitAmount().signum() > 0 &&
                lineReq.creditAmount() != null && lineReq.creditAmount().signum() > 0) {
                throw new ValidationException(String.format("Line %d (%s) cannot have both debit and credit amounts (एकै हरफमा डेबिट र क्रेडिट दुवै हुन सक्दैन)", lineNumber, account.getName()));
            }

            JournalVoucherLine line;
            if (lineReq.debitAmount() != null && lineReq.debitAmount().signum() > 0) {
                line = JournalVoucherLine.ofDebit(
                        lineNumber++, account, lineReq.debitAmount(),
                        lineReq.subledgerType(), lineReq.subledgerId(), lineReq.subledgerName(),
                        lineReq.narration() != null ? lineReq.narration() : request.narration(),
                        lineReq.referenceNo()
                );
            } else if (lineReq.creditAmount() != null && lineReq.creditAmount().signum() > 0) {
                line = JournalVoucherLine.ofCredit(
                        lineNumber++, account, lineReq.creditAmount(),
                        lineReq.subledgerType(), lineReq.subledgerId(), lineReq.subledgerName(),
                        lineReq.narration() != null ? lineReq.narration() : request.narration(),
                        lineReq.referenceNo()
                );
            } else {
                throw new ValidationException(String.format("Line %d (%s) must have either a positive debit or credit amount (सकारात्मक डेबिट वा क्रेडिट रकम अनिवार्य छ)", lineNumber, account.getName()));
            }

            voucher.addLine(line);
        }

        if (Boolean.TRUE.equals(request.postImmediately())) {
            try {
                voucher.post(actor);
            } catch (IllegalStateException ex) {
                throw new ValidationException(ex.getMessage());
            }
        }

        JournalVoucher saved = voucherRepository.save(voucher);
        return toVoucherResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_POST)
    public JournalVoucherResponse postVoucher(Long tenantId, Long companyId, Long voucherId, String actor) {
        JournalVoucher voucher = voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Journal voucher " + voucherId + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && voucher.getBranchId() != null
                && !selectedBranch.equals(voucher.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Journal voucher " + voucherId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && voucher.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(voucher.getBranchId());
        }

        validateFiscalYearNotLocked(tenantId, companyId, voucher.getVoucherDate(), voucher.getFiscalYearId());

        try {
            voucher.post(actor);
        } catch (IllegalStateException ex) {
            throw new ValidationException(ex.getMessage());
        }

        return toVoucherResponse(voucherRepository.save(voucher));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public JournalVoucherResponse cancelVoucher(Long tenantId, Long companyId, Long voucherId, String reason, String actor) {
        JournalVoucher voucher = voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Journal voucher " + voucherId + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && voucher.getBranchId() != null
                && !selectedBranch.equals(voucher.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Journal voucher " + voucherId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && voucher.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(voucher.getBranchId());
        }

        validateFiscalYearNotLocked(tenantId, companyId, voucher.getVoucherDate(), voucher.getFiscalYearId());

        try {
            voucher.cancel(actor, reason);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new ValidationException(ex.getMessage());
        }

        return toVoucherResponse(voucherRepository.save(voucher));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public JournalVoucherResponse reverseVoucher(Long tenantId, Long companyId, Long voucherId, ReverseVoucherRequest request, String actor) {
        JournalVoucher voucher = voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Journal voucher " + voucherId + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && voucher.getBranchId() != null
                && !selectedBranch.equals(voucher.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Journal voucher " + voucherId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && voucher.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(voucher.getBranchId());
        }

        if (voucher.getStatus() != JournalVoucherStatus.POSTED) {
            throw new ValidationException(String.format(
                    "Only POSTED vouchers can be reversed. Current status is %s (पोस्ट भइसकेको भौचर मात्र उल्टो गर्न सकिन्छ)",
                    voucher.getStatus()));
        }

        if ("REVERSAL".equalsIgnoreCase(voucher.getSourceModule())) {
            throw new ValidationException("Cannot reverse an already existing reversal voucher (उल्टो भौचरलाई पुनः उल्टो गर्न मिल्दैन)");
        }

        // Check if an active reversal already exists for this voucher
        voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "REVERSAL", voucher.getVoucherNumber(), JournalVoucherStatus.CANCELLED
        ).ifPresent(existing -> {
            throw new ValidationException(String.format(
                    "Voucher %s has already been reversed by voucher %s (यो भौचर पहिले नै भौचर %s द्वारा उल्टो भइसकेको छ)",
                    voucher.getVoucherNumber(), existing.getVoucherNumber(), existing.getVoucherNumber()));
        });

        LocalDate revDate = (request != null && request.reversalDate() != null) ? request.reversalDate() : LocalDate.now();
        validateFiscalYearNotLocked(tenantId, companyId, revDate, null);

        Long resolvedFiscalYearId = resolveFiscalYearId(tenantId, companyId, revDate, null);
        String periodKey = resolveFiscalPeriodKey(tenantId, companyId, revDate, resolvedFiscalYearId);
        String reversalNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "REV-" + periodKey + "-");

        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Voucher reversal";
        String narration = String.format("[REVERSAL / उल्टो भौचर] %s (Original: %s)", reason, voucher.getVoucherNumber());

        JournalVoucher reversal = JournalVoucher.createDraft(
                tenantId, companyId, reversalNumber,
                JournalVoucherType.JOURNAL, revDate,
                resolvedFiscalYearId, voucher.getBranchId(),
                narration, "REVERSAL", voucher.getVoucherNumber()
        );

        int lineNum = 1;
        for (JournalVoucherLine origLine : voucher.getLines()) {
            Account account = origLine.getAccount();
            if (!Boolean.TRUE.equals(account.getIsActive())) {
                throw new ValidationException("Cannot reverse voucher because account " + account.getCode() + " - " + account.getName() + " is inactive");
            }
            String lineNarration = String.format("Reversal of Line %d (%s)",
                    origLine.getLineNumber(),
                    origLine.getNarration() != null ? origLine.getNarration() : narration);

            JournalVoucherLine revLine;
            if (origLine.getDebitAmount() != null && origLine.getDebitAmount().signum() > 0) {
                // Invert Debit to Credit
                revLine = JournalVoucherLine.ofCredit(
                        lineNum++, account, origLine.getDebitAmount(),
                        origLine.getSubledgerType(), origLine.getSubledgerId(), origLine.getSubledgerName(),
                        lineNarration, origLine.getReferenceNo()
                );
            } else if (origLine.getCreditAmount() != null && origLine.getCreditAmount().signum() > 0) {
                // Invert Credit to Debit
                revLine = JournalVoucherLine.ofDebit(
                        lineNum++, account, origLine.getCreditAmount(),
                        origLine.getSubledgerType(), origLine.getSubledgerId(), origLine.getSubledgerName(),
                        lineNarration, origLine.getReferenceNo()
                );
            } else {
                continue;
            }
            reversal.addLine(revLine);
        }

        try {
            reversal.post(actor);
        } catch (IllegalStateException ex) {
            throw new ValidationException(ex.getMessage());
        }

        JournalVoucher saved = voucherRepository.save(reversal);
        log.info("Reversed voucher {} with new reversal voucher {} (actor: {})",
                voucher.getVoucherNumber(), saved.getVoucherNumber(), actor);
        return toVoucherResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public JournalVoucherResponse getById(Long tenantId, Long companyId, Long id) {
        JournalVoucher voucher = voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Journal voucher " + id + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && voucher.getBranchId() != null
                && !selectedBranch.equals(voucher.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Journal voucher " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && voucher.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(voucher.getBranchId());
        }

        return toVoucherResponse(voucher);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public Page<JournalVoucherResponse> findVouchers(Long tenantId, Long companyId,
                                                    JournalVoucherType voucherType,
                                                    JournalVoucherStatus status,
                                                    LocalDate fromDate, LocalDate toDate,
                                                    String sourceModule, Pageable pageable) {
        Long selectedBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            return voucherRepository.findInScopeByBranchOrNull(tenantId, companyId, voucherType, status, fromDate, toDate, sourceModule, selectedBranch, pageable)
                    .map(this::toVoucherResponse);
        }
        return voucherRepository.findInScope(tenantId, companyId, voucherType, status, fromDate, toDate, sourceModule, pageable)
                .map(this::toVoucherResponse);
    }

    private String getPrefixForType(JournalVoucherType type) {
        if (type == null) return "JV";
        return switch (type) {
            case PAYMENT -> "PV";
            case RECEIPT -> "RV";
            case CONTRA -> "CV";
            case JOURNAL -> "JV";
        };
    }

    private JournalVoucherResponse toVoucherResponse(JournalVoucher v) {
        List<JournalVoucherLineResponse> lineResponses = v.getLines().stream()
                .map(l -> new JournalVoucherLineResponse(
                        l.getId(),
                        l.getLineNumber(),
                        l.getAccount().getId(),
                        l.getAccount().getCode(),
                        l.getAccount().getName(),
                        l.getDebitAmount(),
                        l.getCreditAmount(),
                        l.getSubledgerType(),
                        l.getSubledgerId(),
                        l.getSubledgerName(),
                        l.getNarration(),
                        l.getReferenceNo()
                ))
                .toList();

        return new JournalVoucherResponse(
                v.getId(),
                v.getVoucherNumber(),
                v.getVoucherType(),
                v.getVoucherDate(),
                v.getVoucherDateNp(),
                v.getFiscalYearId(),
                v.getBranchId(),
                v.getStatus(),
                v.getTotalDebit(),
                v.getTotalCredit(),
                v.getNarration(),
                v.getSourceModule(),
                v.getSourceReference(),
                v.getPostedAt(),
                v.getPostedBy(),
                v.getCancelledAt(),
                v.getCancelledBy(),
                v.getCancellationReason(),
                lineResponses
        );
    }

    private void validateFiscalYearNotLocked(Long tenantId, Long companyId, LocalDate voucherDate, Long fiscalYearId) {
        if (fiscalYearId != null) {
            if (fiscalYearId <= 0) {
                throw new ValidationException("Fiscal year ID must be a positive company fiscal year ID: " + fiscalYearId);
            }
            if (fiscalYearRepository != null) {
                CompanyFiscalYear fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                        .orElseThrow(() -> new ValidationException(
                                "Fiscal year " + fiscalYearId + " does not belong to company " + companyId));
                if (fy.isLocked()) {
                    throw new ValidationException("Cannot post voucher into locked fiscal year: " + fy.getCode() + " (" + fy.getName() + ")");
                }
            }
        }
        if (fiscalYearRepository == null || voucherDate == null) return;
        try {
            List<CompanyFiscalYear> fiscalYears = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            for (CompanyFiscalYear fy : fiscalYears) {
                if (fy.isDateWithinFiscalPeriod(voucherDate) && fy.isLocked()) {
                    throw new ValidationException("Cannot post voucher into locked fiscal year: " + fy.getCode() + " (" + fy.getName() + ")");
                }
            }
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception ex) {
            log.debug("Error checking fiscal year locking: {}", ex.getMessage());
        }
    }

    private Long resolveFiscalYearId(Long tenantId, Long companyId, LocalDate voucherDate, Long providedFiscalYearId) {
        if (providedFiscalYearId != null) {
            if (providedFiscalYearId <= 0) {
                throw new ValidationException("Fiscal year ID must be a positive company fiscal year ID: " + providedFiscalYearId);
            }
            if (fiscalYearRepository != null) {
                fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, providedFiscalYearId)
                        .orElseThrow(() -> new ValidationException(
                                "Fiscal year " + providedFiscalYearId + " does not belong to company " + companyId));
            }
            return providedFiscalYearId;
        }
        if (fiscalYearRepository == null || voucherDate == null) return null;
        try {
            List<CompanyFiscalYear> fiscalYears = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            for (CompanyFiscalYear fy : fiscalYears) {
                if (fy.isDateWithinFiscalPeriod(voucherDate)) {
                    return fy.getId();
                }
            }
        } catch (Exception ex) {
            log.debug("Error resolving fiscal year id: {}", ex.getMessage());
        }
        return null;
    }

    private String resolveFiscalPeriodKey(Long tenantId, Long companyId, LocalDate voucherDate, Long fiscalYearId) {
        if (voucherDate == null) voucherDate = LocalDate.now();
        if (fiscalYearRepository != null) {
            try {
                if (fiscalYearId != null) {
                    Optional<CompanyFiscalYear> fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId);
                    if (fy.isPresent()) {
                        return fy.get().getCode().replaceAll("[^a-zA-Z0-9-]", "");
                    }
                }
                List<CompanyFiscalYear> fiscalYears = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
                for (CompanyFiscalYear fy : fiscalYears) {
                    if (fy.isDateWithinFiscalPeriod(voucherDate)) {
                        return fy.getCode().replaceAll("[^a-zA-Z0-9-]", "");
                    }
                }
            } catch (Exception ex) {
                log.debug("Error resolving fiscal year period key from repo: {}", ex.getMessage());
            }
        }
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(voucherDate);
            int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
            return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
        } catch (Exception ex) {
            return String.valueOf(voucherDate.getYear());
        }
    }
}

