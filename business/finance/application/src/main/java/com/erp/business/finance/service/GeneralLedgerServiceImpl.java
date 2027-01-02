package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.GeneralLedgerLineResponse;
import com.erp.business.finance.dto.GeneralLedgerReportResponse;
import com.erp.business.finance.dto.SubledgerStatementLineResponse;
import com.erp.business.finance.dto.SubledgerStatementResponse;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class GeneralLedgerServiceImpl implements GeneralLedgerService {

    private final AccountRepository accountRepository;
    private final JournalVoucherLineRepository voucherLineRepository;

    private BranchScopeGuard branchScopeGuard;
    private BusinessContextAccessor context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public GeneralLedgerReportResponse getAccountLedger(Long tenantId, Long companyId, Long accountId, Long branchId,
                                                       LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ValidationException(String.format(
                    "From date (%s) cannot be after To date (%s) / सुरु मिति (%s) अन्त्य मिति (%s) भन्दा पछि हुन सक्दैन",
                    fromDate, toDate, fromDate, toDate));
        }

        Account account = accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " not found"));

        if (branchScopeGuard != null) {
            branchId = branchScopeGuard.resolveAuthorizedReadBranch(branchId, true);
        }
        if (branchId != null && account.getBranchId() != null && !branchId.equals(account.getBranchId())) {
            throw new com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException(
                    "Account " + accountId + " does not belong to branch " + branchId);
        }

        boolean includeNullBranchForHo = branchId != null && isHeadOfficeBranch(tenantId, companyId, branchId);
        boolean isDebitNormal = account.getRootType().isDebitNormal();

        // 1. Calculate opening balance as of fromDate
        BigDecimal openingBalance = ZERO;
        if (branchId == null || (account.getBranchId() != null && account.getBranchId().equals(branchId))) {
            openingBalance = account.getOpeningBalance() != null ? account.getOpeningBalance() : ZERO;
        }
        if (fromDate != null) {
            List<Object[]> priorTotals = includeNullBranchForHo
                    ? voucherLineRepository.sumTotalsBeforeDateForHeadOffice(tenantId, companyId, accountId, branchId, fromDate)
                    : voucherLineRepository.sumTotalsBeforeDate(tenantId, companyId, accountId, branchId, fromDate);
            if (priorTotals != null && !priorTotals.isEmpty() && priorTotals.get(0) != null) {
                Object[] row = priorTotals.get(0);
                BigDecimal priorDebit = row[0] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal priorCredit = row[1] instanceof BigDecimal bd ? bd : ZERO;

                if (isDebitNormal) {
                    openingBalance = openingBalance.add(priorDebit).subtract(priorCredit);
                } else {
                    openingBalance = openingBalance.add(priorCredit).subtract(priorDebit);
                }
            }
        }
        openingBalance = openingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        // 2. Fetch posted lines between fromDate and toDate
        List<JournalVoucherLine> lines = includeNullBranchForHo
                ? voucherLineRepository.findLedgerLinesForHeadOffice(tenantId, companyId, accountId, branchId, fromDate, toDate)
                : voucherLineRepository.findLedgerLines(tenantId, companyId, accountId, branchId, fromDate, toDate);

        BigDecimal runningBalance = openingBalance;
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;

        List<GeneralLedgerLineResponse> entries = new ArrayList<>();
        for (JournalVoucherLine line : lines) {
            BigDecimal dr = line.getDebitAmount() != null ? line.getDebitAmount() : ZERO;
            BigDecimal cr = line.getCreditAmount() != null ? line.getCreditAmount() : ZERO;

            totalDebit = totalDebit.add(dr);
            totalCredit = totalCredit.add(cr);

            if (isDebitNormal) {
                runningBalance = runningBalance.add(dr).subtract(cr);
            } else {
                runningBalance = runningBalance.add(cr).subtract(dr);
            }

            entries.add(new GeneralLedgerLineResponse(
                    line.getJournalVoucher().getId(),
                    line.getJournalVoucher().getVoucherNumber(),
                    line.getJournalVoucher().getVoucherType().name(),
                    line.getJournalVoucher().getVoucherDate(),
                    line.getJournalVoucher().getVoucherDateNp(),
                    line.getNarration(),
                    line.getReferenceNo(),
                    line.getSubledgerName(),
                    dr,
                    cr,
                    runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
            ));
        }

        BigDecimal closingBalance = runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new GeneralLedgerReportResponse(
                branchId,
                account.getId(),
                account.getCode(),
                account.getName(),
                account.getRootType().name(),
                account.getCurrency(),
                fromDate,
                toDate,
                openingBalance,
                totalDebit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalCredit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                closingBalance,
                entries
        );
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public SubledgerStatementResponse getSubledgerStatement(
            Long tenantId, Long companyId, SubledgerType subledgerType, Long subledgerId,
            Long accountId, Long branchId, LocalDate fromDate, LocalDate toDate) {

        if (branchScopeGuard != null) {
            branchId = branchScopeGuard.resolveAuthorizedReadBranch(branchId, true);
        }

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (subledgerType == null || subledgerType == SubledgerType.NONE) {
            throw new ValidationException("A valid subledger party type (CUSTOMER/SUPPLIER) is required");
        }
        if (subledgerId == null) {
            throw new ValidationException("Subledger party ID is required");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ValidationException(String.format(
                    "From date (%s) cannot be after To date (%s) / सुरु मिति (%s) अन्त्य मिति (%s) भन्दा पछि हुन सक्दैन",
                    fromDate, toDate, fromDate, toDate));
        }

        Account account = null;
        boolean isDebitNormal = (subledgerType == SubledgerType.CUSTOMER);
        if (accountId != null) {
            account = accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId)
                    .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " not found"));
            isDebitNormal = account.getRootType().isDebitNormal();
        }

        boolean includeNullBranchForHo = branchId != null && isHeadOfficeBranch(tenantId, companyId, branchId);

        // 1. Calculate opening balance as of fromDate
        BigDecimal openingBalance = ZERO;
        if (fromDate != null) {
            List<Object[]> priorTotals = includeNullBranchForHo
                    ? voucherLineRepository.sumSubledgerTotalsBeforeDateForHeadOffice(
                            tenantId, companyId, subledgerType, subledgerId, accountId, branchId, fromDate)
                    : voucherLineRepository.sumSubledgerTotalsBeforeDate(
                            tenantId, companyId, subledgerType, subledgerId, accountId, branchId, fromDate);
            if (priorTotals != null && !priorTotals.isEmpty() && priorTotals.get(0) != null) {
                Object[] row = priorTotals.get(0);
                BigDecimal priorDebit = row[0] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal priorCredit = row[1] instanceof BigDecimal bd ? bd : ZERO;

                if (isDebitNormal) {
                    openingBalance = priorDebit.subtract(priorCredit);
                } else {
                    openingBalance = priorCredit.subtract(priorDebit);
                }
            }
        }
        openingBalance = openingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        // 2. Fetch posted subledger lines between fromDate and toDate
        List<JournalVoucherLine> lines = includeNullBranchForHo
                ? voucherLineRepository.findSubledgerLinesForHeadOffice(
                        tenantId, companyId, subledgerType, subledgerId, accountId, branchId, fromDate, toDate)
                : voucherLineRepository.findSubledgerLines(
                        tenantId, companyId, subledgerType, subledgerId, accountId, branchId, fromDate, toDate);

        BigDecimal runningBalance = openingBalance;
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        String resolvedSubledgerName = null;

        List<SubledgerStatementLineResponse> entries = new ArrayList<>();
        for (JournalVoucherLine line : lines) {
            if (resolvedSubledgerName == null && line.getSubledgerName() != null && !line.getSubledgerName().isBlank()) {
                resolvedSubledgerName = line.getSubledgerName();
            }

            BigDecimal dr = line.getDebitAmount() != null ? line.getDebitAmount() : ZERO;
            BigDecimal cr = line.getCreditAmount() != null ? line.getCreditAmount() : ZERO;

            totalDebit = totalDebit.add(dr);
            totalCredit = totalCredit.add(cr);

            if (isDebitNormal) {
                runningBalance = runningBalance.add(dr).subtract(cr);
            } else {
                runningBalance = runningBalance.add(cr).subtract(dr);
            }

            entries.add(new SubledgerStatementLineResponse(
                    line.getJournalVoucher().getId(),
                    line.getJournalVoucher().getVoucherNumber(),
                    line.getJournalVoucher().getVoucherType().name(),
                    line.getJournalVoucher().getVoucherDate(),
                    line.getJournalVoucher().getVoucherDateNp(),
                    line.getAccount() != null ? line.getAccount().getCode() : null,
                    line.getAccount() != null ? line.getAccount().getName() : null,
                    line.getNarration(),
                    line.getReferenceNo(),
                    dr,
                    cr,
                    runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
            ));
        }

        if (resolvedSubledgerName == null) {
            resolvedSubledgerName = subledgerType.name() + " #" + subledgerId;
        }

        BigDecimal closingBalance = runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new SubledgerStatementResponse(
                subledgerType,
                subledgerId,
                resolvedSubledgerName,
                account != null ? account.getId() : null,
                account != null ? account.getCode() : null,
                account != null ? account.getName() : null,
                branchId,
                fromDate,
                toDate,
                openingBalance,
                totalDebit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalCredit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                closingBalance,
                entries
        );
    }
}

