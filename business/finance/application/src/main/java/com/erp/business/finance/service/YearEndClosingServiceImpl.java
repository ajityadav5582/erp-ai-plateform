package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.ExecuteYearEndClosingRequest;
import com.erp.business.finance.dto.YearEndClosingPreviewResponse;
import com.erp.business.finance.dto.YearEndClosingResultResponse;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class YearEndClosingServiceImpl implements YearEndClosingService {

    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final AccountRepository accountRepository;
    private final JournalVoucherRepository voucherRepository;
    private final JournalVoucherLineRepository voucherLineRepository;
    private final CompanyFinanceConfigRepository configRepository;
    private final DocumentNumberService documentNumberService;

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public YearEndClosingPreviewResponse previewClosing(Long tenantId, Long companyId, Long fiscalYearId) {
        CompanyFiscalYear fy = loadFiscalYear(tenantId, companyId, fiscalYearId);
        List<String> warnings = new ArrayList<>();

        if (fy.isLocked()) {
            warnings.add("Fiscal year " + fy.getCode() + " is already locked and closed (आर्थिक वर्ष पहिले नै बन्द गरिएको छ)");
        }

        long draftCount = voucherRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(
                tenantId, companyId, fiscalYearId, JournalVoucherStatus.DRAFT);
        if (draftCount > 0) {
            warnings.add(String.format("There are %d unposted DRAFT vouchers in this fiscal year. Please post or cancel them before closing. (प्रविष्टि नभएका %d वटा ड्राफ्ट भौचरहरू छन्)", draftCount, draftCount));
        }

        Account retainedEarningsAccount = resolveRetainedEarningsAccount(tenantId, companyId);
        if (retainedEarningsAccount == null) {
            warnings.add("Retained Earnings account (संचित नाफा/जगेडा कोष खाता - A/C 3020) is not configured in Finance Defaults.");
        }

        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Object[]> totals = voucherLineRepository.sumTotalsByAccount(
                tenantId, companyId, fy.getStartDateAd(), fy.getEndDateAd());

        Map<Long, BigDecimal[]> accountTotalsMap = new HashMap<>();
        if (totals != null) {
            for (Object[] row : totals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                accountTotalsMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        BigDecimal totalRevenue = ZERO;
        BigDecimal totalExpense = ZERO;
        List<YearEndClosingPreviewResponse.AccountClosingLine> nominalAccounts = new ArrayList<>();
        List<YearEndClosingPreviewResponse.AccountRolloverLine> balanceSheetAccounts = new ArrayList<>();

        for (Account acc : accounts) {
            BigDecimal[] drCr = accountTotalsMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal dr = drCr[0];
            BigDecimal cr = drCr[1];

            BigDecimal opening = acc.getOpeningBalance() != null ? acc.getOpeningBalance() : ZERO;
            if (acc.getRootType().isDebitNormal()) {
                dr = dr.add(opening);
            } else {
                cr = cr.add(opening);
            }

            if (acc.getRootType() == AccountRootType.REVENUE) {
                BigDecimal netRevenue = cr.subtract(dr);
                if (netRevenue.signum() != 0) {
                    totalRevenue = totalRevenue.add(netRevenue);
                    nominalAccounts.add(new YearEndClosingPreviewResponse.AccountClosingLine(
                            acc.getId(),
                            acc.getCode(),
                            acc.getName(),
                            acc.getRootType(),
                            netRevenue.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                            netRevenue.signum() > 0 ? "DEBIT" : "CREDIT",
                            netRevenue.abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                    ));
                }
            } else if (acc.getRootType() == AccountRootType.EXPENSE) {
                BigDecimal netExpense = dr.subtract(cr);
                if (netExpense.signum() != 0) {
                    totalExpense = totalExpense.add(netExpense);
                    nominalAccounts.add(new YearEndClosingPreviewResponse.AccountClosingLine(
                            acc.getId(),
                            acc.getCode(),
                            acc.getName(),
                            acc.getRootType(),
                            netExpense.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                            netExpense.signum() > 0 ? "CREDIT" : "DEBIT",
                            netExpense.abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                    ));
                }
            } else {
                // Balance sheet account
                BigDecimal endingBalance = acc.getRootType().isDebitNormal() ? dr.subtract(cr) : cr.subtract(dr);
                balanceSheetAccounts.add(new YearEndClosingPreviewResponse.AccountRolloverLine(
                        acc.getId(),
                        acc.getCode(),
                        acc.getName(),
                        acc.getRootType(),
                        opening.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        endingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        endingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                ));
            }
        }

        BigDecimal netProfitOrLoss = totalRevenue.subtract(totalExpense).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        boolean isProfit = netProfitOrLoss.compareTo(ZERO) >= 0;
        boolean canClose = !fy.isLocked() && draftCount == 0 && retainedEarningsAccount != null;

        return new YearEndClosingPreviewResponse(
                fy.getId(),
                fy.getCode(),
                fy.getName(),
                fy.getStartDateAd(),
                fy.getEndDateAd(),
                fy.getStartDateBs(),
                fy.getEndDateBs(),
                totalRevenue.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalExpense.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                netProfitOrLoss,
                isProfit,
                retainedEarningsAccount != null ? retainedEarningsAccount.getId() : null,
                retainedEarningsAccount != null ? retainedEarningsAccount.getCode() : null,
                retainedEarningsAccount != null ? retainedEarningsAccount.getName() : null,
                nominalAccounts,
                balanceSheetAccounts,
                draftCount,
                canClose,
                warnings
        );
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CLOSE_YEAR)
    public YearEndClosingResultResponse executeClosing(Long tenantId, Long companyId, ExecuteYearEndClosingRequest request, String actor) {
        CompanyFiscalYear fy = loadFiscalYear(tenantId, companyId, request.fiscalYearId());
        if (fy.isLocked()) {
            throw new ValidationException(String.format("Fiscal year %s is already locked/closed (आर्थिक वर्ष पहिले नै बन्द भइसकेको छ)", fy.getCode()));
        }

        long draftCount = voucherRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(
                tenantId, companyId, fy.getId(), JournalVoucherStatus.DRAFT);
        if (draftCount > 0) {
            throw new ValidationException(String.format("Cannot close fiscal year with %d unposted draft vouchers. Please post or cancel them first. (प्रविष्टि नभएका %d वटा ड्राफ्ट भौचरहरू छन्)", draftCount, draftCount));
        }

        Account retainedEarningsAccount = resolveRetainedEarningsAccount(tenantId, companyId);
        if (retainedEarningsAccount == null) {
            throw new ValidationException("Retained Earnings account (संचित नाफा/जगेडा कोष खाता - A/C 3020) is not configured in Company Finance Defaults.");
        }

        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Object[]> totals = voucherLineRepository.sumTotalsByAccount(
                tenantId, companyId, fy.getStartDateAd(), fy.getEndDateAd());

        Map<Long, BigDecimal[]> accountTotalsMap = new HashMap<>();
        if (totals != null) {
            for (Object[] row : totals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                accountTotalsMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        BigDecimal totalRevenue = ZERO;
        BigDecimal totalExpense = ZERO;
        Map<Account, BigDecimal> revenueToClose = new HashMap<>();
        Map<Account, BigDecimal> expenseToClose = new HashMap<>();
        Map<Account, BigDecimal> balanceSheetEndings = new HashMap<>();

        for (Account acc : accounts) {
            BigDecimal[] drCr = accountTotalsMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal dr = drCr[0];
            BigDecimal cr = drCr[1];

            BigDecimal opening = acc.getOpeningBalance() != null ? acc.getOpeningBalance() : ZERO;
            if (acc.getRootType().isDebitNormal()) {
                dr = dr.add(opening);
            } else {
                cr = cr.add(opening);
            }

            if (acc.getRootType() == AccountRootType.REVENUE) {
                BigDecimal netRevenue = cr.subtract(dr);
                if (netRevenue.signum() != 0) {
                    totalRevenue = totalRevenue.add(netRevenue);
                    revenueToClose.put(acc, netRevenue);
                }
            } else if (acc.getRootType() == AccountRootType.EXPENSE) {
                BigDecimal netExpense = dr.subtract(cr);
                if (netExpense.signum() != 0) {
                    totalExpense = totalExpense.add(netExpense);
                    expenseToClose.put(acc, netExpense);
                }
            } else {
                BigDecimal endingBalance = acc.getRootType().isDebitNormal() ? dr.subtract(cr) : cr.subtract(dr);
                balanceSheetEndings.put(acc, endingBalance);
            }
        }

        BigDecimal netProfitOrLoss = totalRevenue.subtract(totalExpense).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        LocalDate closingDate = request.closingDate() != null ? request.closingDate() : fy.getEndDateAd();
        String periodKey = fy.getCode().replace("/", "-");
        String voucherNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "JV-CLOSE-" + periodKey + "-");

        String narration = (request.narration() != null && !request.narration().isBlank())
                ? request.narration().trim()
                : String.format("Year-End Nominal Closing & Retained Earnings Transfer for FY %s (आर्थिक वर्ष %s अन्त्य हिसाब मिलान)", fy.getCode(), fy.getCode());

        JournalVoucher closingVoucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.JOURNAL, closingDate,
                fy.getId(), null, narration,
                "YEAR_END_CLOSING", fy.getCode()
        );

        int lineNo = 1;

        // 1. Zero out Revenue accounts (Debit if credit balance, Credit if debit balance)
        for (Map.Entry<Account, BigDecimal> entry : revenueToClose.entrySet()) {
            Account acc = entry.getKey();
            BigDecimal amount = entry.getValue();
            if (amount.signum() > 0) {
                closingVoucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, acc, amount, SubledgerType.NONE, null, null,
                        "Close revenue to Retained Earnings / आम्दानी खाता बन्द", fy.getCode()));
            } else if (amount.signum() < 0) {
                closingVoucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, acc, amount.abs(), SubledgerType.NONE, null, null,
                        "Close revenue reversal to Retained Earnings", fy.getCode()));
            }
        }

        // 2. Zero out Expense accounts (Credit if debit balance, Debit if credit balance)
        for (Map.Entry<Account, BigDecimal> entry : expenseToClose.entrySet()) {
            Account acc = entry.getKey();
            BigDecimal amount = entry.getValue();
            if (amount.signum() > 0) {
                closingVoucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, acc, amount, SubledgerType.NONE, null, null,
                        "Close expense to Retained Earnings / खर्च खाता बन्द", fy.getCode()));
            } else if (amount.signum() < 0) {
                closingVoucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, acc, amount.abs(), SubledgerType.NONE, null, null,
                        "Close expense reversal to Retained Earnings", fy.getCode()));
            }
        }

        // 3. Balance transfer to Retained Earnings
        if (netProfitOrLoss.signum() > 0) {
            // Net Profit -> Credit Retained Earnings
            closingVoucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, retainedEarningsAccount, netProfitOrLoss, SubledgerType.NONE, null, null,
                    String.format("Transfer Net Profit for FY %s to Retained Earnings (खुद नाफा जगेडा कोषमा सारियो)", fy.getCode()),
                    fy.getCode()));
        } else if (netProfitOrLoss.signum() < 0) {
            // Net Loss -> Debit Retained Earnings
            closingVoucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, retainedEarningsAccount, netProfitOrLoss.abs(), SubledgerType.NONE, null, null,
                    String.format("Transfer Net Loss for FY %s to Retained Earnings (खुद नोक्सान जगेडा कोषमा सारियो)", fy.getCode()),
                    fy.getCode()));
        }

        // Post closing voucher
        if (!closingVoucher.getLines().isEmpty()) {
            closingVoucher.post(actor);
            voucherRepository.save(closingVoucher);
        }

        // 4. Opening Balance Rollover:
        // Nominal accounts reset to zero opening balance
        for (Account acc : accounts) {
            if (acc.getRootType() == AccountRootType.REVENUE || acc.getRootType() == AccountRootType.EXPENSE) {
                acc.updateOpeningBalance(ZERO);
                accountRepository.save(acc);
            }
        }

        // Balance Sheet accounts roll forward ending balances to opening balance
        int rolledCount = 0;
        for (Map.Entry<Account, BigDecimal> entry : balanceSheetEndings.entrySet()) {
            Account acc = entry.getKey();
            BigDecimal endingBalance = entry.getValue();

            // If it is the retained earnings account, incorporate this year's profit or loss
            if (acc.getId().equals(retainedEarningsAccount.getId())) {
                endingBalance = endingBalance.add(netProfitOrLoss);
            }

            acc.updateOpeningBalance(endingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP));
            accountRepository.save(acc);
            rolledCount++;
        }

        // 5. Lock closed fiscal year
        fy.lock(actor);
        if (request.nextFiscalYearId() != null) {
            fy.deactivate();
        }
        fiscalYearRepository.save(fy);

        // 6. If target next fiscal year is provided, deactivate any existing active row first,
        // flush so the single-active partial unique index holds, then activate the next fiscal year.
        String nextFyCode = null;
        if (request.nextFiscalYearId() != null) {
            CompanyFiscalYear nextFy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(
                    tenantId, companyId, request.nextFiscalYearId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target next fiscal year " + request.nextFiscalYearId() + " not found"));
            List<CompanyFiscalYear> existingYears =
                    fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            if (existingYears != null) {
                for (CompanyFiscalYear existing : existingYears) {
                    if (existing.isActive() && !request.nextFiscalYearId().equals(existing.getId())) {
                        existing.deactivate();
                        fiscalYearRepository.save(existing);
                    }
                }
            }
            fiscalYearRepository.flush();
            nextFy.activate();
            fiscalYearRepository.save(nextFy);
            nextFyCode = nextFy.getCode();
        }

        log.info("Year-end closing successfully executed for FY {} by actor {}. Closing voucher: {}, Net: NPR {}",
                fy.getCode(), actor, closingVoucher.getVoucherNumber(), netProfitOrLoss);

        return new YearEndClosingResultResponse(
                closingVoucher.getId(),
                closingVoucher.getVoucherNumber(),
                netProfitOrLoss,
                netProfitOrLoss.compareTo(ZERO) >= 0,
                retainedEarningsAccount.getCode(),
                revenueToClose.size() + expenseToClose.size(),
                rolledCount,
                fy.getCode(),
                nextFyCode,
                String.format("Fiscal year %s successfully closed. Net %s of NPR %s transferred to Retained Earnings (%s). %d balance sheet accounts rolled forward.",
                        fy.getCode(),
                        netProfitOrLoss.compareTo(ZERO) >= 0 ? "Profit" : "Loss",
                        netProfitOrLoss.abs().setScale(2, RoundingMode.HALF_UP),
                        retainedEarningsAccount.getCode(),
                        rolledCount)
        );
    }

    private CompanyFiscalYear loadFiscalYear(Long tenantId, Long companyId, Long fiscalYearId) {
        return fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                .orElseThrow(() -> new ResourceNotFoundException("Fiscal year " + fiscalYearId + " not found for company " + companyId));
    }

    private Account resolveRetainedEarningsAccount(Long tenantId, Long companyId) {
        // 1. Try company finance config
        CompanyFinanceConfig config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId).orElse(null);
        if (config != null && config.getDefaultRetainedEarningsAccount() != null) {
            return config.getDefaultRetainedEarningsAccount();
        }

        // 2. Try account classification RETAINED_EARNINGS
        Account byClassification = accountRepository.findFirstByTenantIdAndCompanyIdAndClassification(
                tenantId, companyId, AccountClassification.RETAINED_EARNINGS).orElse(null);
        if (byClassification != null) {
            return byClassification;
        }

        // 3. Try account code 3020
        Account acc3020 = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "3020").orElse(null);
        if (acc3020 != null && acc3020.getRootType() == AccountRootType.EQUITY) {
            return acc3020;
        }

        // 3. Try any EQUITY account with retained in name
        List<Account> equityAccounts = accountRepository.findByTenantIdAndCompanyIdAndRootTypeOrderByCodeAsc(
                tenantId, companyId, AccountRootType.EQUITY);
        return equityAccounts.stream()
                .filter(a -> a.getName().toLowerCase().contains("retained") ||
                             (a.getNameNepali() != null && a.getNameNepali().contains("जगेडा")) ||
                             (a.getNameNepali() != null && a.getNameNepali().contains("मुनाफा")))
                .findFirst()
                .orElse(equityAccounts.isEmpty() ? null : equityAccounts.get(0));
    }
}

