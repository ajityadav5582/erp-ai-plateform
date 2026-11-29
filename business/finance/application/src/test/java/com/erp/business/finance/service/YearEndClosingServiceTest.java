package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.dto.ExecuteYearEndClosingRequest;
import com.erp.business.finance.dto.YearEndClosingPreviewResponse;
import com.erp.business.finance.dto.YearEndClosingResultResponse;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class YearEndClosingServiceTest {

    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private JournalVoucherLineRepository voucherLineRepository;
    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private DocumentNumberService documentNumberService;

    @InjectMocks
    private YearEndClosingServiceImpl closingService;

    private final Long tenantId = 1L;
    private final Long companyId = 1L;
    private final Long fiscalYearId = 100L;

    private CompanyFiscalYear fiscalYear;
    private Account revenueAccount;
    private Account expenseAccount;
    private Account retainedEarningsAccount;
    private Account cashAccount;

    @BeforeEach
    void setUp() {
        fiscalYear = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "FY 2080/81", "2080/81",
                "2080-04-01", "2081-03-31",
                LocalDate.of(2023, 7, 17), LocalDate.of(2024, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fiscalYear, "id", fiscalYearId);

        AccountGroup revenueGroup = AccountGroup.create(tenantId, companyId, "4000", "Revenue", "बिक्री", AccountRootType.REVENUE, null, 4);
        AccountGroup expenseGroup = AccountGroup.create(tenantId, companyId, "6000", "Expenses", "खर्च", AccountRootType.EXPENSE, null, 6);
        AccountGroup equityGroup = AccountGroup.create(tenantId, companyId, "3000", "Equity", "पूँजी", AccountRootType.EQUITY, null, 3);
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);

        revenueAccount = Account.create(tenantId, companyId, revenueGroup, "4010", "Sales Revenue", "बिक्री आम्दानी", false, false, "NPR", true);
        expenseAccount = Account.create(tenantId, companyId, expenseGroup, "6010", "Rent Expense", "भाडा खर्च", false, false, "NPR", true);
        retainedEarningsAccount = Account.create(tenantId, companyId, equityGroup, "3020", "Retained Earnings", "संचित नाफा", false, false, "NPR", true);
        cashAccount = Account.create(tenantId, companyId, assetGroup, "1010", "Cash in Hand", "नगद", true, false, "NPR", true);

        ReflectionTestUtils.setField(revenueAccount, "id", 4010L);
        ReflectionTestUtils.setField(expenseAccount, "id", 6010L);
        ReflectionTestUtils.setField(retainedEarningsAccount, "id", 3020L);
        ReflectionTestUtils.setField(cashAccount, "id", 1010L);
    }

    @Test
    @DisplayName("Preview calculates Net Profit correctly across Revenue and Expense accounts")
    void previewClosing_calculatesNetProfit() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(fiscalYear));
        when(voucherRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(tenantId, companyId, fiscalYearId, JournalVoucherStatus.DRAFT))
                .thenReturn(0L);

        CompanyFinanceConfig config = CompanyFinanceConfig.createDefault(tenantId, companyId);
        config.updateAccounts(null, null, null, null, null, null, null, null, null, retainedEarningsAccount);
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount, retainedEarningsAccount, revenueAccount, expenseAccount));

        // Revenue: 0 Dr, 50,000 Cr. Expense: 20,000 Dr, 0 Cr. Cash: 30,000 Dr, 0 Cr.
        List<Object[]> totals = List.of(
                new Object[]{cashAccount.getId(), new BigDecimal("30000.00"), BigDecimal.ZERO},
                new Object[]{revenueAccount.getId(), BigDecimal.ZERO, new BigDecimal("50000.00")},
                new Object[]{expenseAccount.getId(), new BigDecimal("20000.00"), BigDecimal.ZERO}
        );
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), any(), any()))
                .thenReturn(totals);

        YearEndClosingPreviewResponse preview = closingService.previewClosing(tenantId, companyId, fiscalYearId);

        assertThat(preview.fiscalYearCode()).isEqualTo("2080/81");
        assertThat(preview.totalRevenue()).isEqualByComparingTo("50000.0000");
        assertThat(preview.totalExpense()).isEqualByComparingTo("20000.0000");
        assertThat(preview.netProfitOrLoss()).isEqualByComparingTo("30000.0000");
        assertThat(preview.isProfit()).isTrue();
        assertThat(preview.canClose()).isTrue();
        assertThat(preview.nominalAccountsToClose()).hasSize(2);
        assertThat(preview.balanceSheetAccountsToRoll()).hasSize(2);
    }

    @Test
    @DisplayName("Execute year-end closing creates balanced closing voucher, zeroes nominal accounts, and rolls balance sheet")
    void executeClosing_createsVoucherAndLocksFiscalYear() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(fiscalYear));
        when(voucherRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(tenantId, companyId, fiscalYearId, JournalVoucherStatus.DRAFT))
                .thenReturn(0L);

        CompanyFinanceConfig config = CompanyFinanceConfig.createDefault(tenantId, companyId);
        config.updateAccounts(null, null, null, null, null, null, null, null, null, retainedEarningsAccount);
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount, retainedEarningsAccount, revenueAccount, expenseAccount));

        List<Object[]> totals = List.of(
                new Object[]{cashAccount.getId(), new BigDecimal("30000.00"), BigDecimal.ZERO},
                new Object[]{revenueAccount.getId(), BigDecimal.ZERO, new BigDecimal("50000.00")},
                new Object[]{expenseAccount.getId(), new BigDecimal("20000.00"), BigDecimal.ZERO}
        );
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), any(), any()))
                .thenReturn(totals);
        when(documentNumberService.nextNumber(any(), any(), any(), any(), anyString()))
                .thenReturn("JV-CLOSE-2080-81-001");

        ExecuteYearEndClosingRequest request = new ExecuteYearEndClosingRequest(
                fiscalYearId, null, LocalDate.of(2024, 7, 15), "Closing FY 2080/81");

        YearEndClosingResultResponse result = closingService.executeClosing(tenantId, companyId, request, "senior_accountant");

        assertThat(result.closingVoucherNumber()).isEqualTo("JV-CLOSE-2080-81-001");
        assertThat(result.netProfitOrLoss()).isEqualByComparingTo("30000.0000");
        assertThat(result.isProfit()).isTrue();
        assertThat(fiscalYear.isLocked()).isTrue();
        assertThat(fiscalYear.getLockedBy()).isEqualTo("senior_accountant");

        ArgumentCaptor<JournalVoucher> voucherCaptor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(voucherCaptor.capture());
        JournalVoucher savedVoucher = voucherCaptor.getValue();

        assertThat(savedVoucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(savedVoucher.getTotalDebit()).isEqualByComparingTo(savedVoucher.getTotalCredit());
        assertThat(savedVoucher.getTotalDebit()).isEqualByComparingTo("50000.0000");

        // Verify opening balances were rolled forward
        assertThat(revenueAccount.getOpeningBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(expenseAccount.getOpeningBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(cashAccount.getOpeningBalance()).isEqualByComparingTo("30000.0000");
        assertThat(retainedEarningsAccount.getOpeningBalance()).isEqualByComparingTo("30000.0000");
    }

    @Test
    @DisplayName("Execute year-end closing throws ValidationException if unposted draft vouchers exist")
    void executeClosing_throwsWhenDraftVouchersExist() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(fiscalYear));
        when(voucherRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(tenantId, companyId, fiscalYearId, JournalVoucherStatus.DRAFT))
                .thenReturn(3L);

        ExecuteYearEndClosingRequest request = new ExecuteYearEndClosingRequest(fiscalYearId, null, null, null);

        assertThatThrownBy(() -> closingService.executeClosing(tenantId, companyId, request, "tester"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("unposted draft vouchers");
    }
}
