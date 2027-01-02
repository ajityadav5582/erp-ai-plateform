package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.AgedDocumentItem;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.CashFlowStatementResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.SubledgerAgingItem;
import com.erp.business.finance.dto.SubledgerBalanceSummary;
import com.erp.business.finance.dto.TrialBalanceLineResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import com.erp.business.finance.dto.UnassignedControlAccountLine;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class FinancialReportServiceImpl implements FinancialReportService {

    private final AccountRepository accountRepository;
    private final AccountGroupRepository groupRepository;
    private final JournalVoucherLineRepository voucherLineRepository;

    @Autowired(required = false)
    private CompanyFinanceConfigRepository configRepository;

    @Autowired(required = false)
    private CompanyRepository companyRepository;

    @Autowired(required = false)
    private CompanyFiscalYearRepository fiscalYearRepository;

    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

    public void setConfigRepository(CompanyFinanceConfigRepository configRepository) {
        this.configRepository = configRepository;
    }

    public void setCompanyRepository(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    private BusinessContextAccessor context;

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

    private Long resolveAuthorizedReportBranch(Long requestedBranchId, boolean consolidated) {
        if (consolidated) {
            if (branchScopeGuard != null && !branchScopeGuard.hasAllBranchAccess()) {
                throw new UnauthorizedBranchAccessException("Consolidated financial reports require all-branch access");
            }
            return null;
        }
        if (branchScopeGuard == null) return requestedBranchId;
        return branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
    }

    private Long resolveAuthorizedReportBranch(Long requestedBranchId) {
        return resolveAuthorizedReportBranch(requestedBranchId, false);
    }

    private record FiscalPeriod(LocalDate startDate, LocalDate endDate) {}

    private FiscalPeriod resolveFiscalPeriod(Long tenantId, Long companyId, Long fiscalYearId) {
        if (fiscalYearId == null || fiscalYearRepository == null) return null;
        CompanyFiscalYear year = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                .orElseThrow(() -> new ValidationException("Fiscal year does not belong to the active tenant and company"));
        if (year.getStartDateAd() == null || year.getEndDateAd() == null) {
            throw new ValidationException("Selected fiscal year is missing its AD date bounds");
        }
        return new FiscalPeriod(year.getStartDateAd(), year.getEndDateAd());
    }

    private LocalDate defaultAsOfDate(FiscalPeriod period) {
        LocalDate today = LocalDate.now();
        if (period == null) return today;
        if (today.isBefore(period.startDate())) return period.startDate();
        return today.isAfter(period.endDate()) ? period.endDate() : today;
    }

    private void validateWithinFiscalPeriod(FiscalPeriod period, LocalDate fromDate, LocalDate toDate) {
        if (period == null) return;
        if (fromDate.isBefore(period.startDate()) || toDate.isAfter(period.endDate())) {
            throw new ValidationException("Report dates must fall within the selected fiscal year ("
                    + period.startDate() + " to " + period.endDate() + ")");
        }
    }

    private List<Object[]> sumReportTotals(Long tenantId, Long companyId, Long branchId, Long fiscalYearId,
                                           LocalDate fromDate, LocalDate toDate) {
        boolean includeNullBranchForHo = branchId != null && isHeadOfficeBranch(tenantId, companyId, branchId);
        if (fiscalYearId == null) {
            return includeNullBranchForHo
                    ? voucherLineRepository.sumTotalsByAccountForHeadOffice(tenantId, companyId, branchId, fromDate, toDate)
                    : voucherLineRepository.sumTotalsByAccount(tenantId, companyId, branchId, fromDate, toDate);
        }
        return includeNullBranchForHo
                ? voucherLineRepository.sumTotalsByAccountForFiscalYearAndHeadOffice(tenantId, companyId, branchId, fiscalYearId, fromDate, toDate)
                : voucherLineRepository.sumTotalsByAccountForFiscalYear(tenantId, companyId, branchId, fiscalYearId, fromDate, toDate);
    }

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, Long branchId, Long fiscalYearId, LocalDate asOfDate, boolean consolidated) {
        branchId = resolveAuthorizedReportBranch(branchId, consolidated);
        FiscalPeriod fiscalPeriod = resolveFiscalPeriod(tenantId, companyId, fiscalYearId);
        LocalDate targetDate = asOfDate != null ? asOfDate : defaultAsOfDate(fiscalPeriod);
        LocalDate periodStart = fiscalPeriod != null ? fiscalPeriod.startDate() : LocalDate.MIN;
        validateWithinFiscalPeriod(fiscalPeriod, targetDate, targetDate);
        String asOfDateNp = NepaliDateConverter.format(targetDate);

        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Object[]> totals = sumReportTotals(tenantId, companyId, branchId, fiscalYearId, periodStart, targetDate);

        Map<Long, BigDecimal[]> accountTotalsMap = new HashMap<>();
        if (totals != null) {
            for (Object[] row : totals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                accountTotalsMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        BigDecimal grandTotalDebit = ZERO;
        BigDecimal grandTotalCredit = ZERO;
        List<TrialBalanceLineResponse> lines = new ArrayList<>();

        for (Account acc : accounts) {
            if (branchId != null && acc.getBranchId() != null && !acc.getBranchId().equals(branchId)) {
                continue;
            }

            BigDecimal[] drCr = accountTotalsMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal dr = drCr[0];
            BigDecimal cr = drCr[1];

            // Factor in opening balance if present (for branch-filtered, only include if account belongs to that branch)
            boolean includeOpening = (branchId == null) || (acc.getBranchId() != null && acc.getBranchId().equals(branchId));
            if (includeOpening && acc.getOpeningBalance() != null && acc.getOpeningBalance().signum() != 0) {
                if (acc.getRootType().isDebitNormal()) {
                    dr = dr.add(acc.getOpeningBalance());
                } else {
                    cr = cr.add(acc.getOpeningBalance());
                }
            }

            BigDecimal netDr = ZERO;
            BigDecimal netCr = ZERO;

            if (dr.compareTo(cr) > 0) {
                netDr = dr.subtract(cr);
            } else if (cr.compareTo(dr) > 0) {
                netCr = cr.subtract(dr);
            }

            if (netDr.signum() > 0 || netCr.signum() > 0) {
                grandTotalDebit = grandTotalDebit.add(netDr);
                grandTotalCredit = grandTotalCredit.add(netCr);

                lines.add(new TrialBalanceLineResponse(
                        acc.getId(),
                        acc.getCode(),
                        acc.getName(),
                        acc.getAccountGroup() != null ? acc.getAccountGroup().getName() : "",
                        acc.getRootType(),
                        netDr.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        netCr.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                ));
            }
        }

        boolean isBalanced = grandTotalDebit.compareTo(grandTotalCredit) == 0;

        return new TrialBalanceResponse(
                branchId,
                targetDate,
                asOfDateNp,
                grandTotalDebit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grandTotalCredit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                isBalanced,
                lines
        );
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId, Long branchId, Long fiscalYearId, LocalDate fromDate, LocalDate toDate, boolean consolidated) {
        branchId = resolveAuthorizedReportBranch(branchId, consolidated);
        FiscalPeriod fiscalPeriod = resolveFiscalPeriod(tenantId, companyId, fiscalYearId);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ValidationException(String.format(
                    "From date (%s) cannot be after To date (%s) / सुरु मिति (%s) अन्त्य मिति (%s) भन्दा पछि हुन सक्दैन",
                    fromDate, toDate, fromDate, toDate));
        }
        LocalDate to = toDate != null ? toDate : defaultAsOfDate(fiscalPeriod);
        LocalDate from = fromDate != null ? fromDate : (fiscalPeriod != null ? fiscalPeriod.startDate() : to.withDayOfYear(1));
        validateWithinFiscalPeriod(fiscalPeriod, from, to);

        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Object[]> totals = sumReportTotals(tenantId, companyId, branchId, fiscalYearId, from, to);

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
        BigDecimal totalCogs = ZERO;
        BigDecimal totalOperatingExpenses = ZERO;

        List<ProfitLossResponse.FinancialReportAccountLine> revenueLines = new ArrayList<>();
        List<ProfitLossResponse.FinancialReportAccountLine> cogsLines = new ArrayList<>();
        List<ProfitLossResponse.FinancialReportAccountLine> expenseLines = new ArrayList<>();

        for (Account acc : accounts) {
            if (branchId != null && acc.getBranchId() != null && !acc.getBranchId().equals(branchId)) {
                continue;
            }

            BigDecimal[] drCr = accountTotalsMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal dr = drCr[0];
            BigDecimal cr = drCr[1];

            if (acc.getRootType() == AccountRootType.REVENUE) {
                BigDecimal netRevenue = cr.subtract(dr);
                if (netRevenue.signum() != 0) {
                    totalRevenue = totalRevenue.add(netRevenue);
                    revenueLines.add(new ProfitLossResponse.FinancialReportAccountLine(
                            acc.getId(), acc.getCode(), acc.getName(),
                            acc.getAccountGroup() != null ? acc.getAccountGroup().getName() : "",
                            netRevenue.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                }
            } else if (acc.getRootType() == AccountRootType.EXPENSE) {
                BigDecimal netExpense = dr.subtract(cr);
                if (netExpense.signum() != 0) {
                    if (acc.resolveClassification().isCogs()) {
                        // COGS group (cost of goods sold, direct materials, kitchen consumption)
                        totalCogs = totalCogs.add(netExpense);
                        cogsLines.add(new ProfitLossResponse.FinancialReportAccountLine(
                                acc.getId(), acc.getCode(), acc.getName(),
                                acc.getAccountGroup() != null ? acc.getAccountGroup().getName() : "",
                                netExpense.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                    } else {
                        // Operating Expense group
                        totalOperatingExpenses = totalOperatingExpenses.add(netExpense);
                        expenseLines.add(new ProfitLossResponse.FinancialReportAccountLine(
                                acc.getId(), acc.getCode(), acc.getName(),
                                acc.getAccountGroup() != null ? acc.getAccountGroup().getName() : "",
                                netExpense.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                    }
                }
            }
        }

        BigDecimal grossProfit = totalRevenue.subtract(totalCogs).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal netProfitOrLoss = grossProfit.subtract(totalOperatingExpenses).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new ProfitLossResponse(
                branchId,
                from,
                to,
                totalRevenue.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalCogs.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grossProfit,
                totalOperatingExpenses.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grossProfit, // operating income before extra taxes
                netProfitOrLoss,
                revenueLines,
                cogsLines,
                expenseLines
        );
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, Long branchId, Long fiscalYearId, LocalDate asOfDate, boolean consolidated) {
        branchId = resolveAuthorizedReportBranch(branchId, consolidated);
        FiscalPeriod fiscalPeriod = resolveFiscalPeriod(tenantId, companyId, fiscalYearId);
        LocalDate targetDate = asOfDate != null ? asOfDate : defaultAsOfDate(fiscalPeriod);
        LocalDate periodStart = fiscalPeriod != null ? fiscalPeriod.startDate() : LocalDate.MIN;
        validateWithinFiscalPeriod(fiscalPeriod, targetDate, targetDate);
        String asOfDateNp = NepaliDateConverter.format(targetDate);

        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Object[]> totals = sumReportTotals(tenantId, companyId, branchId, fiscalYearId, periodStart, targetDate);

        Map<Long, BigDecimal[]> accountTotalsMap = new HashMap<>();
        if (totals != null) {
            for (Object[] row : totals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                accountTotalsMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        // Compute Current Year Profit to fold into Equity (respecting branchId)
        ProfitLossResponse pl = generateProfitAndLoss(tenantId, companyId, branchId, fiscalYearId, periodStart, targetDate, consolidated);
        BigDecimal currentPeriodProfit = pl.netProfitOrLoss();

        Map<String, List<BalanceSheetResponse.BalanceSheetAccountLine>> assetSectionsMap = new HashMap<>();
        Map<String, List<BalanceSheetResponse.BalanceSheetAccountLine>> liabilitySectionsMap = new HashMap<>();
        Map<String, List<BalanceSheetResponse.BalanceSheetAccountLine>> equitySectionsMap = new HashMap<>();

        BigDecimal totalAssets = ZERO;
        BigDecimal totalLiabilities = ZERO;
        BigDecimal totalEquity = ZERO;

        for (Account acc : accounts) {
            if (branchId != null && acc.getBranchId() != null && !acc.getBranchId().equals(branchId)) {
                continue;
            }

            BigDecimal[] drCr = accountTotalsMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal dr = drCr[0];
            BigDecimal cr = drCr[1];

            boolean includeOpening = (branchId == null) || (acc.getBranchId() != null && acc.getBranchId().equals(branchId));
            if (includeOpening && acc.getOpeningBalance() != null && acc.getOpeningBalance().signum() != 0) {
                if (acc.getRootType().isDebitNormal()) {
                    dr = dr.add(acc.getOpeningBalance());
                } else {
                    cr = cr.add(acc.getOpeningBalance());
                }
            }

            String groupName = acc.getAccountGroup() != null ? acc.getAccountGroup().getName() : "General";

            if (acc.getRootType() == AccountRootType.ASSET) {
                BigDecimal balance = dr.subtract(cr);
                if (balance.signum() != 0) {
                    totalAssets = totalAssets.add(balance);
                    assetSectionsMap.computeIfAbsent(groupName, k -> new ArrayList<>())
                            .add(new BalanceSheetResponse.BalanceSheetAccountLine(acc.getId(), acc.getCode(), acc.getName(), balance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                }
            } else if (acc.getRootType() == AccountRootType.LIABILITY) {
                BigDecimal balance = cr.subtract(dr);
                if (balance.signum() != 0) {
                    totalLiabilities = totalLiabilities.add(balance);
                    liabilitySectionsMap.computeIfAbsent(groupName, k -> new ArrayList<>())
                            .add(new BalanceSheetResponse.BalanceSheetAccountLine(acc.getId(), acc.getCode(), acc.getName(), balance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                }
            } else if (acc.getRootType() == AccountRootType.EQUITY) {
                BigDecimal balance = cr.subtract(dr);
                if (balance.signum() != 0) {
                    totalEquity = totalEquity.add(balance);
                    equitySectionsMap.computeIfAbsent(groupName, k -> new ArrayList<>())
                            .add(new BalanceSheetResponse.BalanceSheetAccountLine(acc.getId(), acc.getCode(), acc.getName(), balance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)));
                }
            }
        }

        // Add Current Year Profit/Loss line to Equity
        if (currentPeriodProfit.signum() != 0) {
            totalEquity = totalEquity.add(currentPeriodProfit);
        }

        BigDecimal totalLiabilitiesAndEquity = totalLiabilities.add(totalEquity).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        boolean isBalanced = totalAssets.setScale(2, RoundingMode.HALF_UP).compareTo(totalLiabilitiesAndEquity.setScale(2, RoundingMode.HALF_UP)) == 0;

        List<BalanceSheetResponse.BalanceSheetGroupSection> assetSections = toSectionsList(assetSectionsMap);
        List<BalanceSheetResponse.BalanceSheetGroupSection> liabilitySections = toSectionsList(liabilitySectionsMap);
        List<BalanceSheetResponse.BalanceSheetGroupSection> equitySections = toSectionsList(equitySectionsMap);

        return new BalanceSheetResponse(
                branchId,
                targetDate,
                asOfDateNp,
                totalAssets.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalLiabilities.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalEquity.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                currentPeriodProfit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalLiabilitiesAndEquity,
                isBalanced,
                assetSections,
                liabilitySections,
                equitySections
        );
    }

    private List<BalanceSheetResponse.BalanceSheetGroupSection> toSectionsList(Map<String, List<BalanceSheetResponse.BalanceSheetAccountLine>> map) {
        return map.entrySet().stream()
                .map(e -> {
                    BigDecimal sectionTotal = e.getValue().stream()
                            .map(BalanceSheetResponse.BalanceSheetAccountLine::balance)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    return new BalanceSheetResponse.BalanceSheetGroupSection(e.getKey(), sectionTotal, e.getValue());
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId, Long branchId, Long fiscalYearId, LocalDate fromDate, LocalDate toDate, boolean consolidated) {
        final Long effectiveBranchId = resolveAuthorizedReportBranch(branchId, consolidated);
        FiscalPeriod fiscalPeriod = resolveFiscalPeriod(tenantId, companyId, fiscalYearId);
        LocalDate end = toDate != null ? toDate : defaultAsOfDate(fiscalPeriod);
        LocalDate start = fromDate != null ? fromDate : (fiscalPeriod != null ? fiscalPeriod.startDate() : end.withDayOfMonth(1));
        LocalDate periodStart = fiscalPeriod != null ? fiscalPeriod.startDate() : LocalDate.MIN;
        validateWithinFiscalPeriod(fiscalPeriod, start, end);

        if (start.isAfter(end)) {
            throw new ValidationException("From date cannot be after to date");
        }

        String fromDateNp = NepaliDateConverter.format(start);
        String toDateNp = NepaliDateConverter.format(end);

        List<Account> allAccounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        List<Account> cashBankAccounts = allAccounts.stream()
                .filter(a -> Boolean.TRUE.equals(a.getIsBankOrCash()))
                .filter(a -> effectiveBranchId == null || a.getBranchId() == null || a.getBranchId().equals(effectiveBranchId))
                .toList();

        // 1. Opening Balances for Cash & Bank Accounts (up to start.minusDays(1))
        List<Object[]> openingTotals = sumReportTotals(tenantId, companyId, effectiveBranchId, fiscalYearId, periodStart, start.minusDays(1));
        Map<Long, BigDecimal[]> openingMap = new HashMap<>();
        if (openingTotals != null) {
            for (Object[] row : openingTotals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                openingMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        // 2. Period Movements for Cash & Bank Accounts (start to end)
        List<Object[]> periodTotals = sumReportTotals(tenantId, companyId, effectiveBranchId, fiscalYearId, start, end);
        Map<Long, BigDecimal[]> periodMap = new HashMap<>();
        if (periodTotals != null) {
            for (Object[] row : periodTotals) {
                Long accId = (Long) row[0];
                BigDecimal dr = row[1] instanceof BigDecimal bd ? bd : ZERO;
                BigDecimal cr = row[2] instanceof BigDecimal bd ? bd : ZERO;
                periodMap.put(accId, new BigDecimal[]{dr, cr});
            }
        }

        BigDecimal grandOpeningCash = ZERO;
        BigDecimal grandClosingCash = ZERO;
        List<CashFlowStatementResponse.CashAccountBreakdown> accountBreakdowns = new ArrayList<>();

        for (Account acc : cashBankAccounts) {
            boolean includeOpening = (branchId == null) || (acc.getBranchId() != null && acc.getBranchId().equals(branchId));
            BigDecimal initial = (includeOpening && acc.getOpeningBalance() != null) ? acc.getOpeningBalance() : ZERO;
            BigDecimal[] preDrCr = openingMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal openingBal = initial.add(preDrCr[0]).subtract(preDrCr[1]);

            BigDecimal[] curDrCr = periodMap.getOrDefault(acc.getId(), new BigDecimal[]{ZERO, ZERO});
            BigDecimal inflow = curDrCr[0];
            BigDecimal outflow = curDrCr[1];
            BigDecimal closingBal = openingBal.add(inflow).subtract(outflow);

            grandOpeningCash = grandOpeningCash.add(openingBal);
            grandClosingCash = grandClosingCash.add(closingBal);

            accountBreakdowns.add(new CashFlowStatementResponse.CashAccountBreakdown(
                    acc.getId(),
                    acc.getCode(),
                    acc.getName(),
                    acc.getNameNepali(),
                    openingBal.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    inflow.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    outflow.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    closingBal.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
            ));
        }

        // 3. Classify Cash Transactions into Activities (NAS 7 / NFRS)
        boolean includeNullBranchForHo = effectiveBranchId != null
                && isHeadOfficeBranch(tenantId, companyId, effectiveBranchId);
        List<Long> cashVoucherIds;
        if (fiscalYearId == null) {
            cashVoucherIds = includeNullBranchForHo
                    ? voucherLineRepository.findVoucherIdsWithCashOrBankForHeadOffice(tenantId, companyId, effectiveBranchId, start, end)
                    : voucherLineRepository.findVoucherIdsWithCashOrBank(tenantId, companyId, effectiveBranchId, start, end);
        } else {
            cashVoucherIds = includeNullBranchForHo
                    ? voucherLineRepository.findVoucherIdsWithCashOrBankForFiscalYearAndHeadOffice(tenantId, companyId, effectiveBranchId, fiscalYearId, start, end)
                    : voucherLineRepository.findVoucherIdsWithCashOrBankForFiscalYear(tenantId, companyId, effectiveBranchId, fiscalYearId, start, end);
        }

        Map<String, BigDecimal> operatingMap = new LinkedHashMap<>();
        Map<String, BigDecimal> investingMap = new LinkedHashMap<>();
        Map<String, BigDecimal> financingMap = new LinkedHashMap<>();

        if (!cashVoucherIds.isEmpty()) {
            List<JournalVoucherLine> lines = voucherLineRepository.findLinesByVoucherIds(tenantId, companyId, cashVoucherIds);
            Map<Long, List<JournalVoucherLine>> linesByVoucher = lines.stream()
                    .collect(Collectors.groupingBy(l -> l.getJournalVoucher().getId()));

            for (List<JournalVoucherLine> voucherLines : linesByVoucher.values()) {
                if (voucherLines.isEmpty()) continue;

                BigDecimal cashDebit = ZERO;
                BigDecimal cashCredit = ZERO;
                for (JournalVoucherLine l : voucherLines) {
                    if (Boolean.TRUE.equals(l.getAccount().getIsBankOrCash())) {
                        cashDebit = cashDebit.add(l.getDebitAmount() != null ? l.getDebitAmount() : ZERO);
                        cashCredit = cashCredit.add(l.getCreditAmount() != null ? l.getCreditAmount() : ZERO);
                    }
                }
                BigDecimal netCashChange = cashDebit.subtract(cashCredit);
                if (netCashChange.signum() == 0) {
                    continue;
                }

                for (JournalVoucherLine l : voucherLines) {
                    if (Boolean.TRUE.equals(l.getAccount().getIsBankOrCash())) {
                        continue;
                    }
                    BigDecimal dr = l.getDebitAmount() != null ? l.getDebitAmount() : ZERO;
                    BigDecimal cr = l.getCreditAmount() != null ? l.getCreditAmount() : ZERO;
                    BigDecimal lineCashEffect = cr.subtract(dr);

                    classifyCashLine(l, lineCashEffect, operatingMap, investingMap, financingMap);
                }
            }
        }

        CashFlowStatementResponse.CashFlowSection opSection = buildSection(
                "Operating Activities (सञ्चालन क्रियाकलापहरू)",
                "सञ्चालन क्रियाकलापबाट नगद प्रवाह",
                operatingMap
        );

        CashFlowStatementResponse.CashFlowSection invSection = buildSection(
                "Investing Activities (लगानी क्रियाकलापहरू)",
                "लगानी क्रियाकलापबाट नगद प्रवाह",
                investingMap
        );

        CashFlowStatementResponse.CashFlowSection finSection = buildSection(
                "Financing Activities (वित्तीय क्रियाकलापहरू)",
                "वित्तीय क्रियाकलापबाट नगद प्रवाह",
                financingMap
        );

        BigDecimal netOp = opSection.totalAmount();
        BigDecimal netInv = invSection.totalAmount();
        BigDecimal netFin = finSection.totalAmount();
        BigDecimal totalNetCashFlow = netOp.add(netInv).add(netFin).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal expectedDelta = grandClosingCash.subtract(grandOpeningCash).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        boolean isReconciled = totalNetCashFlow.setScale(2, RoundingMode.HALF_UP).compareTo(expectedDelta.setScale(2, RoundingMode.HALF_UP)) == 0;

        return new CashFlowStatementResponse(
                branchId,
                start,
                end,
                fromDateNp,
                toDateNp,
                netOp,
                netInv,
                netFin,
                totalNetCashFlow,
                grandOpeningCash.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grandClosingCash.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                isReconciled,
                opSection,
                invSection,
                finSection,
                accountBreakdowns
        );
    }

    private void classifyCashLine(JournalVoucherLine line, BigDecimal amount,
                                  Map<String, BigDecimal> operatingMap,
                                  Map<String, BigDecimal> investingMap,
                                  Map<String, BigDecimal> financingMap) {
        if (amount.signum() == 0) return;

        Account acc = line.getAccount();
        AccountClassification classification = acc.resolveClassification();
        AccountRootType root = acc.getRootType();
        String sourceModule = line.getJournalVoucher() != null ? line.getJournalVoucher().getSourceModule() : null;

        // 1. Investing Activities: Fixed Assets, PPE, Capital Investments
        if (classification.isFixedAsset()) {
            String label = amount.signum() > 0 ? "Proceeds from Sale of Fixed Assets / Investments" : "Purchase of Property, Plant & Equipment (Fixed Assets)";
            investingMap.merge(label, amount, BigDecimal::add);
            return;
        }

        // 2. Financing Activities: Equity, Share Capital, Long-term Loans / Borrowings
        if (classification.isFinancing()) {
            String label = amount.signum() > 0 ? "Proceeds from Share Capital & Loan Borrowings" : "Repayment of Loans & Capital Drawings";
            financingMap.merge(label, amount, BigDecimal::add);
            return;
        }

        // 3. Operating Activities: Customers, Suppliers, Taxes, Operating Expenses
        if (classification == AccountClassification.OPERATING_REVENUE || classification == AccountClassification.SALES_DISCOUNT || classification == AccountClassification.SALES_RETURN || line.getSubledgerType() == SubledgerType.CUSTOMER || classification == AccountClassification.ACCOUNTS_RECEIVABLE || "SALES".equalsIgnoreCase(sourceModule) || "POS".equalsIgnoreCase(sourceModule) || "CUSTOMER_RECEIPT".equalsIgnoreCase(sourceModule)) {
            String label = amount.signum() > 0 ? "Cash Receipts from Customers & Sales" : "Customer Sales Refunds & Reversals";
            operatingMap.merge(label, amount, BigDecimal::add);
        } else if (classification.isTaxOrDuty()) {
            String label = amount.signum() > 0 ? "Statutory Tax & Duties Refunds" : "Taxes & Duties Paid (VAT/TDS to Inland Revenue)";
            operatingMap.merge(label, amount, BigDecimal::add);
        } else if (classification.isCogs() || line.getSubledgerType() == SubledgerType.SUPPLIER || classification == AccountClassification.ACCOUNTS_PAYABLE || "PROCUREMENT".equalsIgnoreCase(sourceModule) || "LANDED_COST".equalsIgnoreCase(sourceModule)) {
            String label = amount.signum() > 0 ? "Supplier Refunds & Purchase Returns" : "Cash Paid to Suppliers & Vendors";
            operatingMap.merge(label, amount, BigDecimal::add);
        } else if (root == AccountRootType.EXPENSE) {
            String label = amount.signum() > 0 ? "Operating Expense Reimbursements" : "Cash Paid for Operating Expenses (Rent, Salary, Utilities)";
            operatingMap.merge(label, amount, BigDecimal::add);
        } else {
            String label = amount.signum() > 0 ? "Other Operating Inflows" : "Other Operating Cash Payments";
            operatingMap.merge(label, amount, BigDecimal::add);
        }
    }

    private CashFlowStatementResponse.CashFlowSection buildSection(String title, String titleNepali, Map<String, BigDecimal> map) {
        List<CashFlowStatementResponse.CashFlowLine> lines = new ArrayList<>();
        BigDecimal total = ZERO;

        for (Map.Entry<String, BigDecimal> entry : map.entrySet()) {
            BigDecimal val = entry.getValue();
            if (val.signum() != 0) {
                total = total.add(val);
                String flowType = val.signum() >= 0 ? "INFLOW" : "OUTFLOW";
                String nepaliDesc = translateToNepali(entry.getKey());
                lines.add(new CashFlowStatementResponse.CashFlowLine(
                        entry.getKey(),
                        nepaliDesc,
                        val.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        flowType
                ));
            }
        }

        return new CashFlowStatementResponse.CashFlowSection(
                title,
                titleNepali,
                total.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                lines
        );
    }

    private String translateToNepali(String key) {
        return switch (key) {
            case "Cash Receipts from Customers & Sales" -> "ग्राहक तथा बिक्रीबाट नगद असुली";
            case "Customer Sales Refunds & Reversals" -> "ग्राहक फिर्ता तथा शोधभर्ना";
            case "Cash Paid to Suppliers & Vendors" -> "आपूर्तिकर्ता तथा साहुलाई भुक्तानी";
            case "Supplier Refunds & Purchase Returns" -> "आपूर्तिकर्ताबाट शोधभर्ना";
            case "Taxes & Duties Paid (VAT/TDS to Inland Revenue)" -> "आन्तरिक राजस्व कार्यालयलाई कर तथा भ्याट/टीडीएस भुक्तानी";
            case "Statutory Tax & Duties Refunds" -> "कर तथा भ्याट फिर्ता";
            case "Cash Paid for Operating Expenses (Rent, Salary, Utilities)" -> "सञ्चालन खर्चहरू (भाडा, तलब, बिजुली आदि) भुक्तानी";
            case "Operating Expense Reimbursements" -> "सञ्चालन खर्च शोधभर्ना";
            case "Proceeds from Sale of Fixed Assets / Investments" -> "स्थिर सम्पत्ति तथा लगानी बिक्रीबाट प्राप्त रकम";
            case "Purchase of Property, Plant & Equipment (Fixed Assets)" -> "स्थिर सम्पत्ति (प्लान्ट, मेसिनरी, भवन) खरिद";
            case "Proceeds from Share Capital & Loan Borrowings" -> "शेयर पूँजी तथा ऋण सापटीबाट प्राप्त रकम";
            case "Repayment of Loans & Capital Drawings" -> "ऋण सावाँ भुक्तानी तथा लाभांश वितरण";
            case "Other Operating Inflows" -> "अन्य सञ्चालन नगद आम्दानी";
            default -> "अन्य नगद भुक्तानी";
        };
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public ArApAgingReportResponse generateAgingReport(
            Long tenantId, Long companyId, SubledgerType subledgerType, Long branchId, LocalDate asOfDate) {

        branchId = resolveAuthorizedReportBranch(branchId);

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        SubledgerType targetType = subledgerType != null ? subledgerType : SubledgerType.CUSTOMER;
        if (targetType != SubledgerType.CUSTOMER && targetType != SubledgerType.SUPPLIER) {
            throw new ValidationException("Aging report is only supported for CUSTOMER or SUPPLIER subledgers");
        }

        LocalDate targetDate = asOfDate != null ? asOfDate : LocalDate.now();
        String asOfDateNp = NepaliDateConverter.format(targetDate);

        String companyName = "Company " + companyId;
        String companyPan = "";
        if (companyRepository != null) {
            var comp = companyRepository.findByTenantIdAndId(tenantId, companyId).orElse(null);
            if (comp != null) {
                if (comp.getCompanyName() != null) companyName = comp.getCompanyName();
                if (comp.getPanNumber() != null) companyPan = comp.getPanNumber();
            }
        }

        Account controlAccount = null;
        if (configRepository != null) {
            var cfg = configRepository.findByTenantIdAndCompanyId(tenantId, companyId).orElse(null);
            if (cfg != null) {
                controlAccount = (targetType == SubledgerType.CUSTOMER)
                        ? cfg.getDefaultReceivableAccount()
                        : cfg.getDefaultPayableAccount();
            }
        }
        if (controlAccount == null) {
            AccountClassification targetClass = (targetType == SubledgerType.CUSTOMER)
                    ? AccountClassification.ACCOUNTS_RECEIVABLE
                    : AccountClassification.ACCOUNTS_PAYABLE;
            controlAccount = accountRepository.findFirstByTenantIdAndCompanyIdAndClassification(tenantId, companyId, targetClass).orElse(null);
        }
        if (controlAccount == null) {
            String defaultCode = (targetType == SubledgerType.CUSTOMER) ? "1030" : "2010";
            controlAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, defaultCode).orElse(null);
        }

        Long controlAccountId = controlAccount != null ? controlAccount.getId() : null;

        boolean includeNullBranchForHo = branchId != null && isHeadOfficeBranch(tenantId, companyId, branchId);
        List<JournalVoucherLine> lines = includeNullBranchForHo
                ? voucherLineRepository.findLinesForAgingForHeadOffice(
                        tenantId, companyId, targetType, controlAccountId, branchId, targetDate)
                : voucherLineRepository.findLinesForAging(
                        tenantId, companyId, targetType, controlAccountId, branchId, targetDate);

        Map<Long, List<JournalVoucherLine>> linesByParty = lines.stream()
                .filter(l -> l.getSubledgerId() != null)
                .collect(Collectors.groupingBy(JournalVoucherLine::getSubledgerId, LinkedHashMap::new, Collectors.toList()));

        BigDecimal totalCurrent = ZERO;
        BigDecimal total1To30 = ZERO;
        BigDecimal total31To60 = ZERO;
        BigDecimal total61To90 = ZERO;
        BigDecimal totalOver90 = ZERO;
        BigDecimal total91To180 = ZERO;
        BigDecimal totalOver180 = ZERO;
        BigDecimal grandTotal = ZERO;

        List<SubledgerAgingItem> items = new ArrayList<>();
        boolean isDebitNormal = (targetType == SubledgerType.CUSTOMER);

        for (Map.Entry<Long, List<JournalVoucherLine>> entry : linesByParty.entrySet()) {
            Long partyId = entry.getKey();
            List<JournalVoucherLine> partyLines = entry.getValue();

            String partyName = null;
            for (JournalVoucherLine pl : partyLines) {
                if (pl.getSubledgerName() != null && !pl.getSubledgerName().isBlank()) {
                    partyName = pl.getSubledgerName();
                    break;
                }
            }
            if (partyName == null) {
                partyName = targetType.name() + " #" + partyId;
            }

            BigDecimal totalPositive = ZERO;
            BigDecimal totalNegative = ZERO;
            List<JournalVoucherLine> positiveLines = new ArrayList<>();

            for (JournalVoucherLine l : partyLines) {
                BigDecimal dr = l.getDebitAmount() != null ? l.getDebitAmount() : ZERO;
                BigDecimal cr = l.getCreditAmount() != null ? l.getCreditAmount() : ZERO;

                if (isDebitNormal) {
                    if (dr.signum() > 0) {
                        totalPositive = totalPositive.add(dr);
                        positiveLines.add(l);
                    }
                    if (cr.signum() > 0) {
                        totalNegative = totalNegative.add(cr);
                    }
                } else {
                    if (cr.signum() > 0) {
                        totalPositive = totalPositive.add(cr);
                        positiveLines.add(l);
                    }
                    if (dr.signum() > 0) {
                        totalNegative = totalNegative.add(dr);
                    }
                }
            }

            BigDecimal netOutstanding = totalPositive.subtract(totalNegative);

            BigDecimal currentAmt = ZERO;
            BigDecimal d1To30 = ZERO;
            BigDecimal d31To60 = ZERO;
            BigDecimal d61To90 = ZERO;
            BigDecimal dOver90 = ZERO;
            BigDecimal d91To180 = ZERO;
            BigDecimal dOver180 = ZERO;
            List<AgedDocumentItem> docItems = new ArrayList<>();

            if (netOutstanding.signum() > 0) {
                BigDecimal remainingSettlement = totalNegative;

                for (JournalVoucherLine posLine : positiveLines) {
                    BigDecimal origAmt = isDebitNormal ? posLine.getDebitAmount() : posLine.getCreditAmount();
                    if (origAmt == null) origAmt = ZERO;

                    BigDecimal settledAmt;
                    BigDecimal balanceAmt;

                    if (remainingSettlement.compareTo(origAmt) >= 0) {
                        settledAmt = origAmt;
                        balanceAmt = ZERO;
                        remainingSettlement = remainingSettlement.subtract(origAmt);
                    } else if (remainingSettlement.signum() > 0) {
                        settledAmt = remainingSettlement;
                        balanceAmt = origAmt.subtract(remainingSettlement);
                        remainingSettlement = ZERO;
                    } else {
                        settledAmt = ZERO;
                        balanceAmt = origAmt;
                    }

                    if (balanceAmt.signum() > 0) {
                        LocalDate vDate = posLine.getJournalVoucher().getVoucherDate();
                        long days = ChronoUnit.DAYS.between(vDate, targetDate);
                        String bucket;

                        if (days <= 0) {
                            bucket = "CURRENT";
                            currentAmt = currentAmt.add(balanceAmt);
                        } else if (days <= 30) {
                            bucket = "1-30";
                            d1To30 = d1To30.add(balanceAmt);
                        } else if (days <= 60) {
                            bucket = "31-60";
                            d31To60 = d31To60.add(balanceAmt);
                        } else if (days <= 90) {
                            bucket = "61-90";
                            d61To90 = d61To90.add(balanceAmt);
                        } else if (days <= 180) {
                            bucket = "91-180";
                            d91To180 = d91To180.add(balanceAmt);
                            dOver90 = dOver90.add(balanceAmt);
                        } else {
                            bucket = ">180";
                            dOver180 = dOver180.add(balanceAmt);
                            dOver90 = dOver90.add(balanceAmt);
                        }

                        docItems.add(new AgedDocumentItem(
                                posLine.getJournalVoucher().getId(),
                                posLine.getJournalVoucher().getVoucherNumber(),
                                vDate,
                                posLine.getJournalVoucher().getVoucherDateNp(),
                                null,
                                days,
                                origAmt.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                                settledAmt.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                                balanceAmt.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                                bucket
                        ));
                    }
                }
            }

            BigDecimal partyTotal = currentAmt.add(d1To30).add(d31To60).add(d61To90).add(dOver90);

            if (partyTotal.signum() != 0 || !docItems.isEmpty()) {
                items.add(new SubledgerAgingItem(
                        partyId,
                        String.valueOf(partyId),
                        partyName,
                        "",
                        "",
                        currentAmt.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        d1To30.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        d31To60.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        d61To90.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        dOver90.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        d91To180.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        dOver180.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        partyTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        docItems
                ));

                totalCurrent = totalCurrent.add(currentAmt);
                total1To30 = total1To30.add(d1To30);
                total31To60 = total31To60.add(d31To60);
                total61To90 = total61To90.add(d61To90);
                totalOver90 = totalOver90.add(dOver90);
                total91To180 = total91To180.add(d91To180);
                totalOver180 = totalOver180.add(dOver180);
                grandTotal = grandTotal.add(partyTotal);
            }
        }

        return new ArApAgingReportResponse(
                companyName,
                companyPan,
                targetDate,
                asOfDateNp,
                targetType,
                branchId,
                totalCurrent.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                total1To30.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                total31To60.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                total61To90.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalOver90.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                total91To180.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalOver180.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grandTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                items
        );
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public ControlAccountReconciliationResponse reconcileControlAccount(
            Long tenantId, Long companyId, SubledgerType subledgerType, LocalDate asOfDate) {
        return reconcileControlAccount(tenantId, companyId, subledgerType, null, asOfDate);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_REPORT)
    public ControlAccountReconciliationResponse reconcileControlAccount(
            Long tenantId, Long companyId, SubledgerType subledgerType, Long branchId, LocalDate asOfDate) {

        Long effectiveBranchId = resolveAuthorizedReportBranch(branchId);

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        SubledgerType targetType = subledgerType != null ? subledgerType : SubledgerType.CUSTOMER;
        if (targetType != SubledgerType.CUSTOMER && targetType != SubledgerType.SUPPLIER) {
            throw new ValidationException("Control account reconciliation is only supported for CUSTOMER or SUPPLIER");
        }

        LocalDate targetDate = asOfDate != null ? asOfDate : LocalDate.now();
        String asOfDateNp = NepaliDateConverter.format(targetDate);

        Account controlAccount = null;
        if (configRepository != null) {
            var cfg = configRepository.findByTenantIdAndCompanyId(tenantId, companyId).orElse(null);
            if (cfg != null) {
                controlAccount = (targetType == SubledgerType.CUSTOMER)
                        ? cfg.getDefaultReceivableAccount()
                        : cfg.getDefaultPayableAccount();
            }
        }
        if (controlAccount == null) {
            AccountClassification targetClass = (targetType == SubledgerType.CUSTOMER)
                    ? AccountClassification.ACCOUNTS_RECEIVABLE
                    : AccountClassification.ACCOUNTS_PAYABLE;
            controlAccount = accountRepository.findFirstByTenantIdAndCompanyIdAndClassification(tenantId, companyId, targetClass).orElse(null);
        }
        if (controlAccount == null) {
            String defaultCode = (targetType == SubledgerType.CUSTOMER) ? "1030" : "2010";
            controlAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, defaultCode)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Control account (" + defaultCode + ") not configured for " + targetType));
        }

        boolean isDebitNormal = controlAccount.getRootType().isDebitNormal();

        boolean includeNullBranchForHo = effectiveBranchId != null
                && isHeadOfficeBranch(tenantId, companyId, effectiveBranchId);
        List<JournalVoucherLine> lines;
        if (effectiveBranchId == null) {
            lines = voucherLineRepository.findLinesForReconciliation(
                    tenantId, companyId, controlAccount.getId(), targetDate);
        } else if (includeNullBranchForHo) {
            lines = voucherLineRepository.findLinesForReconciliationForHeadOffice(
                    tenantId, companyId, controlAccount.getId(), effectiveBranchId, targetDate);
        } else {
            lines = voucherLineRepository.findLinesForReconciliation(
                    tenantId, companyId, controlAccount.getId(), effectiveBranchId, targetDate);
        }

        BigDecimal glOpening = controlAccount.getOpeningBalance() != null ? controlAccount.getOpeningBalance() : ZERO;
        BigDecimal totalGlDr = ZERO;
        BigDecimal totalGlCr = ZERO;

        Map<Long, SubledgerStats> subledgerMap = new LinkedHashMap<>();
        List<UnassignedControlAccountLine> unassignedEntries = new ArrayList<>();
        BigDecimal unassignedDr = ZERO;
        BigDecimal unassignedCr = ZERO;

        for (JournalVoucherLine line : lines) {
            BigDecimal dr = line.getDebitAmount() != null ? line.getDebitAmount() : ZERO;
            BigDecimal cr = line.getCreditAmount() != null ? line.getCreditAmount() : ZERO;

            totalGlDr = totalGlDr.add(dr);
            totalGlCr = totalGlCr.add(cr);

            if (line.getSubledgerId() != null && line.getSubledgerType() == targetType) {
                SubledgerStats stats = subledgerMap.computeIfAbsent(
                        line.getSubledgerId(), id -> new SubledgerStats(id, line.getSubledgerName()));
                if (stats.name == null && line.getSubledgerName() != null) {
                    stats.name = line.getSubledgerName();
                }
                stats.debit = stats.debit.add(dr);
                stats.credit = stats.credit.add(cr);
                stats.count++;
            } else {
                unassignedDr = unassignedDr.add(dr);
                unassignedCr = unassignedCr.add(cr);
                unassignedEntries.add(new UnassignedControlAccountLine(
                        line.getJournalVoucher().getId(),
                        line.getJournalVoucher().getVoucherNumber(),
                        line.getJournalVoucher().getVoucherDate(),
                        line.getNarration(),
                        line.getReferenceNo(),
                        dr,
                        cr
                ));
            }
        }

        BigDecimal glBalance = glOpening;
        if (isDebitNormal) {
            glBalance = glBalance.add(totalGlDr).subtract(totalGlCr);
        } else {
            glBalance = glBalance.add(totalGlCr).subtract(totalGlDr);
        }
        glBalance = glBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal subledgerTotal = ZERO;
        List<SubledgerBalanceSummary> breakdown = new ArrayList<>();
        for (SubledgerStats stats : subledgerMap.values()) {
            BigDecimal partyBalance = isDebitNormal
                    ? stats.debit.subtract(stats.credit)
                    : stats.credit.subtract(stats.debit);
            partyBalance = partyBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            subledgerTotal = subledgerTotal.add(partyBalance);

            breakdown.add(new SubledgerBalanceSummary(
                    stats.id,
                    stats.name != null ? stats.name : targetType.name() + " #" + stats.id,
                    stats.debit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    stats.credit.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    partyBalance,
                    stats.count
            ));
        }
        subledgerTotal = subledgerTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal unassignedTotal = isDebitNormal
                ? unassignedDr.subtract(unassignedCr)
                : unassignedCr.subtract(unassignedDr);
        unassignedTotal = unassignedTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal variance = glBalance.subtract(subledgerTotal).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        boolean isReconciled = variance.compareTo(ZERO) == 0;

        return new ControlAccountReconciliationResponse(
                targetType == SubledgerType.CUSTOMER ? "ACCOUNTS_RECEIVABLE" : "ACCOUNTS_PAYABLE",
                controlAccount.getId(),
                controlAccount.getCode(),
                controlAccount.getName(),
                targetDate,
                asOfDateNp,
                glBalance,
                subledgerTotal,
                unassignedTotal,
                variance,
                isReconciled,
                breakdown,
                unassignedEntries
        );
    }

    private static class SubledgerStats {
        final Long id;
        String name;
        BigDecimal debit = ZERO;
        BigDecimal credit = ZERO;
        int count = 0;

        SubledgerStats(Long id, String name) {
            this.id = id;
            this.name = name;
        }
    }
}

