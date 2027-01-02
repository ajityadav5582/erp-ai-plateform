package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.CashFlowStatementResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.erp.platform.common.tenancy.BranchContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FinancialReportServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountGroupRepository groupRepository;
    @Mock
    private JournalVoucherLineRepository voucherLineRepository;
    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private CompanyRepository companyRepository;

    @InjectMocks
    private FinancialReportServiceImpl reportService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    private Account cashAccount;
    private Account bankAccount;
    private Account salesAccount;
    private Account rentExpenseAccount;
    private Account fixedAssetAccount;
    private Account receivableAccount;
    private Account payableAccount;

    @BeforeEach
    void setUp() {
        reportService.setConfigRepository(configRepository);
        reportService.setCompanyRepository(companyRepository);
        BranchContext.setBranchId(1L);

        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);
        AccountGroup fixedAssetGroup = AccountGroup.create(tenantId, companyId, "1200", "Fixed Assets", "स्थिर सम्पत्ति", AccountRootType.ASSET, null, 2);
        AccountGroup liabilityGroup = AccountGroup.create(tenantId, companyId, "2000", "Current Liabilities", "चालु दायित्व", AccountRootType.LIABILITY, null, 1);
        AccountGroup revenueGroup = AccountGroup.create(tenantId, companyId, "4000", "Revenue", "बिक्री आम्दानी", AccountRootType.REVENUE, null, 3);
        AccountGroup expenseGroup = AccountGroup.create(tenantId, companyId, "6000", "Operating Expenses", "सञ्चालन खर्च", AccountRootType.EXPENSE, null, 4);

        cashAccount = Account.create(tenantId, companyId, assetGroup, "1010", "Cash in Hand", "नगद मौज्दात", true, false, "NPR", true);
        bankAccount = Account.create(tenantId, companyId, assetGroup, "1020", "Nabil Bank", "नबिल बैंक", true, true, "NPR", true);
        salesAccount = Account.create(tenantId, companyId, revenueGroup, "4010", "Sales Revenue", "बिक्री आम्दानी", false, false, "NPR", true);
        rentExpenseAccount = Account.create(tenantId, companyId, expenseGroup, "6010", "Office Rent", "कार्यालय भाडा", false, false, "NPR", false);
        fixedAssetAccount = Account.create(tenantId, companyId, fixedAssetGroup, "1210", "Office Equipment", "कार्यालय उपकरण", false, false, "NPR", false);
        receivableAccount = Account.create(tenantId, companyId, assetGroup, "1030", "Accounts Receivable", "आसामी", false, false, "NPR", true);
        payableAccount = Account.create(tenantId, companyId, liabilityGroup, "2010", "Accounts Payable", "साहु", false, false, "NPR", true);

        ReflectionTestUtils.setField(cashAccount, "id", 101L);
        ReflectionTestUtils.setField(bankAccount, "id", 102L);
        ReflectionTestUtils.setField(salesAccount, "id", 401L);
        ReflectionTestUtils.setField(rentExpenseAccount, "id", 601L);
        ReflectionTestUtils.setField(fixedAssetAccount, "id", 121L);
        ReflectionTestUtils.setField(receivableAccount, "id", 1030L);
        ReflectionTestUtils.setField(payableAccount, "id", 2010L);
    }

    @Test
    @DisplayName("generateCashFlowStatement computes operating, investing, and opening/closing cash reconciliation")
    void generateCashFlowStatement_reconcilesCashFlows() {
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount, bankAccount, salesAccount, rentExpenseAccount, fixedAssetAccount));

        // Opening totals before 2024-08-01: Cash opening 5,000, Bank opening 25,000
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), any(), eq(LocalDate.of(2024, 7, 31))))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, new BigDecimal("5000.00"), BigDecimal.ZERO},
                        new Object[]{102L, new BigDecimal("25000.00"), BigDecimal.ZERO}
                ));

        // Period movements:
        // Cash: dr 10,000 (sale), cr 2,000 (rent)
        // Bank: cr 8,000 (equipment purchase)
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), eq(fromDate), eq(toDate)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, new BigDecimal("10000.00"), new BigDecimal("2000.00")},
                        new Object[]{102L, BigDecimal.ZERO, new BigDecimal("8000.00")}
                ));

        // Vouchers touching cash or bank
        when(voucherLineRepository.findVoucherIdsWithCashOrBank(eq(tenantId), eq(companyId), isNull(), eq(fromDate), eq(toDate)))
                .thenReturn(List.of(1L, 2L, 3L));

        // Voucher 1: Cash sale 10,000 (Dr. Cash 10,000, Cr. Sales 10,000)
        JournalVoucher v1 = JournalVoucher.createDraft(tenantId, companyId, "V-1", JournalVoucherType.RECEIPT, fromDate, null, null, "Cash sale", "SALES", "INV-1");
        ReflectionTestUtils.setField(v1, "id", 1L);
        JournalVoucherLine l1a = JournalVoucherLine.ofDebit(1, cashAccount, new BigDecimal("10000.00"), SubledgerType.NONE, null, null, "Sale receipt", "INV-1");
        JournalVoucherLine l1b = JournalVoucherLine.ofCredit(2, salesAccount, new BigDecimal("10000.00"), SubledgerType.NONE, null, null, "Sales revenue", "INV-1");
        ReflectionTestUtils.setField(l1a, "journalVoucher", v1);
        ReflectionTestUtils.setField(l1b, "journalVoucher", v1);

        // Voucher 2: Rent payment 2,000 (Dr. Rent 2,000, Cr. Cash 2,000)
        JournalVoucher v2 = JournalVoucher.createDraft(tenantId, companyId, "V-2", JournalVoucherType.PAYMENT, fromDate, null, null, "Rent payment", "FINANCE", null);
        ReflectionTestUtils.setField(v2, "id", 2L);
        JournalVoucherLine l2a = JournalVoucherLine.ofDebit(1, rentExpenseAccount, new BigDecimal("2000.00"), SubledgerType.NONE, null, null, "Rent", null);
        JournalVoucherLine l2b = JournalVoucherLine.ofCredit(2, cashAccount, new BigDecimal("2000.00"), SubledgerType.NONE, null, null, "Cash payment", null);
        ReflectionTestUtils.setField(l2a, "journalVoucher", v2);
        ReflectionTestUtils.setField(l2b, "journalVoucher", v2);

        // Voucher 3: Equipment purchase 8,000 (Dr. Equipment 8,000, Cr. Bank 8,000)
        JournalVoucher v3 = JournalVoucher.createDraft(tenantId, companyId, "V-3", JournalVoucherType.PAYMENT, fromDate, null, null, "Equipment purchase", "FINANCE", null);
        ReflectionTestUtils.setField(v3, "id", 3L);
        JournalVoucherLine l3a = JournalVoucherLine.ofDebit(1, fixedAssetAccount, new BigDecimal("8000.00"), SubledgerType.NONE, null, null, "Equipment asset", null);
        JournalVoucherLine l3b = JournalVoucherLine.ofCredit(2, bankAccount, new BigDecimal("8000.00"), SubledgerType.NONE, null, null, "Bank payout", null);
        ReflectionTestUtils.setField(l3a, "journalVoucher", v3);
        ReflectionTestUtils.setField(l3b, "journalVoucher", v3);

        when(voucherLineRepository.findLinesByVoucherIds(eq(tenantId), eq(companyId), eq(List.of(1L, 2L, 3L))))
                .thenReturn(List.of(l1a, l1b, l2a, l2b, l3a, l3b));

        CashFlowStatementResponse res = reportService.generateCashFlowStatement(tenantId, companyId, fromDate, toDate);

        assertNotNull(res);
        // Opening balance = 5000 + 25000 = 30,000
        assertEquals(new BigDecimal("30000.0000"), res.openingCashBalance());
        // Operating = +10,000 (Sales) - 2,000 (Rent) = +8,000
        assertEquals(new BigDecimal("8000.0000"), res.netOperatingCashFlow());
        // Investing = -8,000 (Purchase of Fixed Assets)
        assertEquals(new BigDecimal("-8000.0000"), res.netInvestingCashFlow());
        // Net Cash Flow = 8,000 - 8,000 = 0.0000
        assertEquals(new BigDecimal("0.0000"), res.netCashFlow());
        // Closing balance = 30,000 + 0 = 30,000
        assertEquals(new BigDecimal("30000.0000"), res.closingCashBalance());
        assertTrue(res.isReconciled());

        // Account breakdowns
        assertEquals(2, res.cashAccounts().size());
    }

    @Test
    @DisplayName("generateTrialBalance aggregates debits and credits correctly")
    void generateTrialBalance_computesBalances() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount, salesAccount));

        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), any(), eq(asOfDate)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, new BigDecimal("10000.00"), BigDecimal.ZERO},
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("10000.00")}
                ));

        TrialBalanceResponse tb = reportService.generateTrialBalance(tenantId, companyId, asOfDate);

        assertNotNull(tb);
        assertEquals(new BigDecimal("10000.0000"), tb.totalDebit());
        assertEquals(new BigDecimal("10000.0000"), tb.totalCredit());
        assertTrue(tb.isBalanced());
    }

    @Test
    @DisplayName("generateAgingReport for Customer allocates receipts FIFO and buckets overdue amounts")
    void generateAgingReport_accountsReceivable_allocatesFifoAndBuckets() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);
        Long customerId = 10L;

        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1030"))
                .thenReturn(Optional.of(receivableAccount));

        // 3 Invoices:
        // May 15 (108 days old): 10,000
        JournalVoucher v1 = JournalVoucher.createDraft(tenantId, companyId, "SV-1", JournalVoucherType.JOURNAL, LocalDate.of(2024, 5, 15), null, null, "Inv 1", "SALES", "INV-1");
        ReflectionTestUtils.setField(v1, "id", 101L);
        JournalVoucherLine l1 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("10000.00"), SubledgerType.CUSTOMER, customerId, "Ram Stores", "Tax Inv 1", "INV-1");
        v1.addLine(l1);

        // July 5 (57 days old -> 31-60): 15,000
        JournalVoucher v2 = JournalVoucher.createDraft(tenantId, companyId, "SV-2", JournalVoucherType.JOURNAL, LocalDate.of(2024, 7, 5), null, null, "Inv 2", "SALES", "INV-2");
        ReflectionTestUtils.setField(v2, "id", 102L);
        JournalVoucherLine l2 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("15000.00"), SubledgerType.CUSTOMER, customerId, "Ram Stores", "Tax Inv 2", "INV-2");
        v2.addLine(l2);

        // August 10 (21 days old -> 1-30): 8,000
        JournalVoucher v3 = JournalVoucher.createDraft(tenantId, companyId, "SV-3", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 10), null, null, "Inv 3", "SALES", "INV-3");
        ReflectionTestUtils.setField(v3, "id", 103L);
        JournalVoucherLine l3 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("8000.00"), SubledgerType.CUSTOMER, customerId, "Ram Stores", "Tax Inv 3", "INV-3");
        v3.addLine(l3);

        // 1 Payment Receipt: 12,000
        JournalVoucher v4 = JournalVoucher.createDraft(tenantId, companyId, "RV-1", JournalVoucherType.RECEIPT, LocalDate.of(2024, 7, 20), null, null, "Receipt 1", "SALES", "RCT-1");
        ReflectionTestUtils.setField(v4, "id", 104L);
        JournalVoucherLine l4 = JournalVoucherLine.ofCredit(1, receivableAccount, new BigDecimal("12000.00"), SubledgerType.CUSTOMER, customerId, "Ram Stores", "Receipt", "RCT-1");
        v4.addLine(l4);

        when(voucherLineRepository.findLinesForAging(eq(tenantId), eq(companyId), eq(SubledgerType.CUSTOMER), eq(1030L), any(), eq(asOfDate)))
                .thenReturn(List.of(l1, l2, l4, l3));

        ArApAgingReportResponse report = reportService.generateAgingReport(tenantId, companyId, SubledgerType.CUSTOMER, null, asOfDate);

        assertNotNull(report);
        assertEquals(SubledgerType.CUSTOMER, report.subledgerType());
        assertEquals(1, report.items().size());

        // 12,000 payment settled 10,000 (>90) completely and 2,000 of July 5.
        // Remaining:
        // 0 in >90
        // 0 in 61-90
        // 13,000 in 31-60 (15,000 - 2,000)
        // 8,000 in 1-30
        // Total outstanding = 21,000
        assertEquals(new BigDecimal("8000.0000"), report.totalDays1To30());
        assertEquals(new BigDecimal("13000.0000"), report.totalDays31To60());
        assertEquals(new BigDecimal("0.0000"), report.totalDays61To90());
        assertEquals(new BigDecimal("0.0000"), report.totalDaysOver90());
        assertEquals(new BigDecimal("21000.0000"), report.grandTotalOutstanding());

        var customerItem = report.items().get(0);
        assertEquals(customerId, customerItem.subledgerId());
        assertEquals("Ram Stores", customerItem.subledgerName());
        assertEquals(2, customerItem.documents().size());
    }

    @Test
    @DisplayName("generateAgingReport for Supplier allocates payments FIFO against bills")
    void generateAgingReport_accountsPayable_allocatesFifoAndBuckets() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);
        Long supplierId = 20L;

        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2010"))
                .thenReturn(Optional.of(payableAccount));

        // Bill 1: August 25 (6 days old -> 1-30 days): Cr 20,000
        JournalVoucher v1 = JournalVoucher.createDraft(tenantId, companyId, "PV-1", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 25), null, null, "Bill 1", "PROCUREMENT", "BILL-1");
        ReflectionTestUtils.setField(v1, "id", 201L);
        JournalVoucherLine l1 = JournalVoucherLine.ofCredit(1, payableAccount, new BigDecimal("20000.00"), SubledgerType.SUPPLIER, supplierId, "Kathmandu Supplies", "Goods Bill 1", "BILL-1");
        v1.addLine(l1);

        // Bill 2: August 31 (0 days old -> CURRENT): Cr 5,000
        JournalVoucher v2 = JournalVoucher.createDraft(tenantId, companyId, "PV-2", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 31), null, null, "Bill 2", "PROCUREMENT", "BILL-2");
        ReflectionTestUtils.setField(v2, "id", 202L);
        JournalVoucherLine l2 = JournalVoucherLine.ofCredit(1, payableAccount, new BigDecimal("5000.00"), SubledgerType.SUPPLIER, supplierId, "Kathmandu Supplies", "Goods Bill 2", "BILL-2");
        v2.addLine(l2);

        // Payment: August 28: Dr 10,000
        JournalVoucher v3 = JournalVoucher.createDraft(tenantId, companyId, "PAY-1", JournalVoucherType.PAYMENT, LocalDate.of(2024, 8, 28), null, null, "Payment", "PROCUREMENT", "PMT-1");
        ReflectionTestUtils.setField(v3, "id", 203L);
        JournalVoucherLine l3 = JournalVoucherLine.ofDebit(1, payableAccount, new BigDecimal("10000.00"), SubledgerType.SUPPLIER, supplierId, "Kathmandu Supplies", "Payment via cheque", "PMT-1");
        v3.addLine(l3);

        when(voucherLineRepository.findLinesForAging(eq(tenantId), eq(companyId), eq(SubledgerType.SUPPLIER), eq(2010L), any(), eq(asOfDate)))
                .thenReturn(List.of(l1, l3, l2));

        ArApAgingReportResponse report = reportService.generateAgingReport(tenantId, companyId, SubledgerType.SUPPLIER, null, asOfDate);

        assertNotNull(report);
        assertEquals(SubledgerType.SUPPLIER, report.subledgerType());
        assertEquals(new BigDecimal("5000.0000"), report.totalCurrent());
        assertEquals(new BigDecimal("10000.0000"), report.totalDays1To30());
        assertEquals(new BigDecimal("15000.0000"), report.grandTotalOutstanding());
    }

    @Test
    @DisplayName("reconcileControlAccount with complete subledger tagging produces zero variance")
    void reconcileControlAccount_balanced_returnsZeroVariance() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1030"))
                .thenReturn(Optional.of(receivableAccount));

        JournalVoucher v1 = JournalVoucher.createDraft(tenantId, companyId, "SV-1", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 10), null, null, "Inv 1", "SALES", "INV-1");
        ReflectionTestUtils.setField(v1, "id", 301L);
        JournalVoucherLine l1 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("10000.00"), SubledgerType.CUSTOMER, 10L, "Customer A", "Invoice", "INV-1");
        v1.addLine(l1);

        JournalVoucher v2 = JournalVoucher.createDraft(tenantId, companyId, "SV-2", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 12), null, null, "Inv 2", "SALES", "INV-2");
        ReflectionTestUtils.setField(v2, "id", 302L);
        JournalVoucherLine l2 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("15000.00"), SubledgerType.CUSTOMER, 20L, "Customer B", "Invoice", "INV-2");
        v2.addLine(l2);

        when(voucherLineRepository.findLinesForReconciliation(tenantId, companyId, 1030L, asOfDate))
                .thenReturn(List.of(l1, l2));

        ControlAccountReconciliationResponse res = reportService.reconcileControlAccount(tenantId, companyId, SubledgerType.CUSTOMER, asOfDate);

        assertNotNull(res);
        assertEquals("ACCOUNTS_RECEIVABLE", res.accountType());
        assertEquals(new BigDecimal("25000.0000"), res.glControlAccountBalance());
        assertEquals(new BigDecimal("25000.0000"), res.subledgerTotalBalance());
        assertEquals(new BigDecimal("0.0000"), res.unassignedEntriesTotal());
        assertEquals(new BigDecimal("0.0000"), res.variance());
        assertTrue(res.isReconciled());
        assertEquals(2, res.subledgerBreakdown().size());
        assertTrue(res.unassignedEntries().isEmpty());
    }

    @Test
    @DisplayName("reconcileControlAccount with untagged manual JV line flags discrepancy")
    void reconcileControlAccount_unassignedVoucher_flagsDiscrepancy() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1030"))
                .thenReturn(Optional.of(receivableAccount));

        // Subledger tagged line: 10,000 Dr
        JournalVoucher v1 = JournalVoucher.createDraft(tenantId, companyId, "SV-1", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 10), null, null, "Inv 1", "SALES", "INV-1");
        ReflectionTestUtils.setField(v1, "id", 401L);
        JournalVoucherLine l1 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("10000.00"), SubledgerType.CUSTOMER, 10L, "Customer A", "Invoice", "INV-1");
        v1.addLine(l1);

        // Orphan untagged manual line: 3,500 Dr (SubledgerType.NONE, subledgerId = null)
        JournalVoucher v2 = JournalVoucher.createDraft(tenantId, companyId, "JV-99", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 15), null, null, "Manual Adjust", "GENERAL", "MAN-1");
        ReflectionTestUtils.setField(v2, "id", 402L);
        JournalVoucherLine l2 = JournalVoucherLine.ofDebit(1, receivableAccount, new BigDecimal("3500.00"), SubledgerType.NONE, null, null, "Manual AR adjustment", "MAN-1");
        v2.addLine(l2);

        when(voucherLineRepository.findLinesForReconciliation(tenantId, companyId, 1030L, asOfDate))
                .thenReturn(List.of(l1, l2));

        ControlAccountReconciliationResponse res = reportService.reconcileControlAccount(tenantId, companyId, SubledgerType.CUSTOMER, asOfDate);

        assertNotNull(res);
        assertEquals(new BigDecimal("13500.0000"), res.glControlAccountBalance());
        assertEquals(new BigDecimal("10000.0000"), res.subledgerTotalBalance());
        assertEquals(new BigDecimal("3500.0000"), res.unassignedEntriesTotal());
        assertEquals(new BigDecimal("3500.0000"), res.variance());
        org.junit.jupiter.api.Assertions.assertFalse(res.isReconciled());
        assertEquals(1, res.unassignedEntries().size());
        assertEquals("Manual AR adjustment", res.unassignedEntries().get(0).narration());
    }

    @Test
    @DisplayName("generateTrialBalance with branchId excludes other branches and scopes totals to branch")
    void generateTrialBalance_branchFiltered_excludesOtherBranchesAndFiltersTotals() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);
        Long branchId = 1L;

        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account branchTillBr1 = Account.create(tenantId, companyId, assetGroup, "1010-BR1", "Cash Till Branch 1", "नगद १", true, false, "NPR", true);
        branchTillBr1.assignBranch(branchId);
        ReflectionTestUtils.setField(branchTillBr1, "id", 1011L);

        Account branchTillBr2 = Account.create(tenantId, companyId, assetGroup, "1010-BR2", "Cash Till Branch 2", "नगद २", true, false, "NPR", true);
        branchTillBr2.assignBranch(2L);
        ReflectionTestUtils.setField(branchTillBr2, "id", 1012L);

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(branchTillBr1, branchTillBr2, salesAccount));

        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), eq(branchId), any(), eq(asOfDate)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1011L, new BigDecimal("10000.00"), BigDecimal.ZERO},
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("10000.00")}
                ));

        TrialBalanceResponse tb = reportService.generateTrialBalance(tenantId, companyId, branchId, asOfDate);

        assertNotNull(tb);
        assertEquals(branchId, tb.branchId());
        assertEquals(new BigDecimal("10000.0000"), tb.totalDebit());
        assertEquals(new BigDecimal("10000.0000"), tb.totalCredit());
        assertTrue(tb.isBalanced());
        // 1010-BR2 is skipped because it belongs to branch 2
        assertEquals(2, tb.lines().size());
        assertTrue(tb.lines().stream().noneMatch(l -> "1010-BR2".equals(l.accountCode())));
    }

    @Test
    @DisplayName("generateProfitAndLoss with branchId calculates branch-specific revenue and expenses")
    void generateProfitAndLoss_branchFiltered_computesBranchProfit() {
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);
        Long branchId = 1L;

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(salesAccount, rentExpenseAccount));

        when(voucherLineRepository.sumTotalsByAccount(tenantId, companyId, branchId, fromDate, toDate))
                .thenReturn(List.<Object[]>of(
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("50000.00")},
                        new Object[]{601L, new BigDecimal("20000.00"), BigDecimal.ZERO}
                ));

        ProfitLossResponse pl = reportService.generateProfitAndLoss(tenantId, companyId, branchId, fromDate, toDate);

        assertNotNull(pl);
        assertEquals(branchId, pl.branchId());
        assertEquals(new BigDecimal("50000.0000"), pl.totalRevenue());
        assertEquals(new BigDecimal("20000.0000"), pl.totalOperatingExpenses());
        assertEquals(new BigDecimal("30000.0000"), pl.netProfitOrLoss());
        assertEquals(1, pl.revenueLines().size());
        assertEquals(1, pl.expenseLines().size());
    }

    @Test
    @DisplayName("generateBalanceSheet with branchId computes branch assets, liabilities, and folds branch profit")
    void generateBalanceSheet_branchFiltered_foldsBranchNetProfitIntoEquity() {
        LocalDate asOfDate = LocalDate.of(2024, 8, 31);
        Long branchId = 1L;

        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account branchTillBr1 = Account.create(tenantId, companyId, assetGroup, "1010-BR1", "Cash Till Branch 1", "नगद १", true, false, "NPR", true);
        branchTillBr1.assignBranch(branchId);
        ReflectionTestUtils.setField(branchTillBr1, "id", 1011L);

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(branchTillBr1, salesAccount, rentExpenseAccount));

        // For Balance Sheet account totals up to asOfDate and branch P&L folded into equity:
        // Cash Till Br1 (1011L): Dr 30,000
        // Sales (401L): Cr 50,000
        // Rent (601L): Dr 20,000 -> Net Profit 30,000 folded into Equity
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), eq(branchId), any(), eq(asOfDate)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1011L, new BigDecimal("30000.00"), BigDecimal.ZERO},
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("50000.00")},
                        new Object[]{601L, new BigDecimal("20000.00"), BigDecimal.ZERO}
                ));

        BalanceSheetResponse bs = reportService.generateBalanceSheet(tenantId, companyId, branchId, asOfDate);

        assertNotNull(bs);
        assertEquals(branchId, bs.branchId());
        assertEquals(new BigDecimal("30000.0000"), bs.totalAssets());
        assertEquals(new BigDecimal("30000.0000"), bs.totalEquity());
        assertEquals(new BigDecimal("30000.0000"), bs.totalLiabilitiesAndEquity());
        assertTrue(bs.isBalanced());
    }

    @Test
    @DisplayName("generateProfitAndLoss classifies accounts by explicit AccountClassification rather than code prefix")
    void reports_classifyByExplicitClassification() {
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        // Account with arbitrary non-5 code (e.g. 7010) classified explicitly as COST_OF_GOODS_SOLD
        AccountGroup customGroup = AccountGroup.create(tenantId, companyId, "7000", "Custom Direct Head", "प्रत्यक्ष", AccountRootType.EXPENSE, null, 1);
        Account customCogs = Account.create(tenantId, companyId, null, customGroup, "7010", "Subcontract Food Processing", "प्रशोधन", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", false);
        ReflectionTestUtils.setField(customCogs, "id", 701L);

        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(salesAccount, customCogs));

        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), eq(fromDate), eq(toDate)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("100000.00")},
                        new Object[]{701L, new BigDecimal("40000.00"), BigDecimal.ZERO}
                ));

        ProfitLossResponse pl = reportService.generateProfitAndLoss(tenantId, companyId, fromDate, toDate);

        assertNotNull(pl);
        assertEquals(new BigDecimal("100000.0000"), pl.totalRevenue());
        assertEquals(new BigDecimal("40000.0000"), pl.totalCogs());
        assertEquals(new BigDecimal("60000.0000"), pl.grossProfit());
        assertEquals(1, pl.cogsLines().size());
        assertEquals(701L, pl.cogsLines().get(0).accountId());
    }
    @Test
    @DisplayName("consolidated Trial Balance, P&L, and Balance Sheet aggregate all company branches")
    void statements_consolidatedScopeRemainsBalanced() {
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount, salesAccount, rentExpenseAccount));
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, new BigDecimal("300.00"), BigDecimal.ZERO},
                        new Object[]{401L, BigDecimal.ZERO, new BigDecimal("500.00")},
                        new Object[]{601L, new BigDecimal("200.00"), BigDecimal.ZERO}
                ));

        TrialBalanceResponse trialBalance = reportService.generateTrialBalance(
                tenantId, companyId, null, null, toDate, true);
        ProfitLossResponse profitLoss = reportService.generateProfitAndLoss(
                tenantId, companyId, null, null, fromDate, toDate, true);
        BalanceSheetResponse balanceSheet = reportService.generateBalanceSheet(
                tenantId, companyId, null, null, toDate, true);

        assertEquals(trialBalance.totalDebit(), trialBalance.totalCredit());
        assertTrue(trialBalance.isBalanced());
        assertEquals(new BigDecimal("500.0000"), profitLoss.totalRevenue());
        assertEquals(new BigDecimal("200.0000"), profitLoss.totalOperatingExpenses());
        assertEquals(new BigDecimal("300.0000"), profitLoss.netProfitOrLoss());
        assertEquals(balanceSheet.totalAssets(), balanceSheet.totalLiabilitiesAndEquity());
        assertEquals(profitLoss.netProfitOrLoss(), balanceSheet.currentPeriodProfit());
        assertTrue(balanceSheet.isBalanced());
        assertEquals(null, trialBalance.branchId());
        assertEquals(null, profitLoss.branchId());
        assertEquals(null, balanceSheet.branchId());
    }

    @Test
    @DisplayName("cash flow reconciles for a selected branch and consolidated company scope")
    void cashFlow_reconcilesForBranchAndConsolidatedScopes() {
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);
        Long branchId = 1L;
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount));
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), eq(branchId), any(), any()))
                .thenReturn(List.of());
        when(voucherLineRepository.sumTotalsByAccount(eq(tenantId), eq(companyId), isNull(), any(), any()))
                .thenReturn(List.of());
        when(voucherLineRepository.findVoucherIdsWithCashOrBank(eq(tenantId), eq(companyId), eq(branchId), eq(fromDate), eq(toDate)))
                .thenReturn(List.of());
        when(voucherLineRepository.findVoucherIdsWithCashOrBank(eq(tenantId), eq(companyId), isNull(), eq(fromDate), eq(toDate)))
                .thenReturn(List.of());

        CashFlowStatementResponse branch = reportService.generateCashFlowStatement(
                tenantId, companyId, branchId, null, fromDate, toDate, false);
        CashFlowStatementResponse consolidated = reportService.generateCashFlowStatement(
                tenantId, companyId, null, null, fromDate, toDate, true);

        assertEquals(branchId, branch.branchId());
        assertTrue(branch.isReconciled());
        assertEquals(null, consolidated.branchId());
        assertTrue(consolidated.isReconciled());
        verify(voucherLineRepository).findVoucherIdsWithCashOrBank(tenantId, companyId, branchId, fromDate, toDate);
        verify(voucherLineRepository).findVoucherIdsWithCashOrBank(tenantId, companyId, null, fromDate, toDate);
    }

    @Test
    @DisplayName("reconciliation, subledger aging, and cash flow use *ForHeadOffice under HO and strict queries under non-HO")
    void reconciliationAgingAndCashFlow_routeToHeadOfficeVariantsOnlyForHo() {
        com.erp.platform.business.context.BusinessContextAccessor context =
                org.mockito.Mockito.mock(com.erp.platform.business.context.BusinessContextAccessor.class);
        reportService.setContext(context);

        Long hoBranchId = 1L;
        Long nonHoBranchId = 2L;
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        when(context.isHeadOfficeBranch(tenantId, companyId, hoBranchId)).thenReturn(true);
        when(context.isHeadOfficeBranch(tenantId, companyId, nonHoBranchId)).thenReturn(false);
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of(cashAccount));
        when(accountRepository.findFirstByTenantIdAndCompanyIdAndClassification(
                tenantId, companyId, AccountClassification.ACCOUNTS_RECEIVABLE))
                .thenReturn(Optional.of(receivableAccount));

        // HO queries route to *ForHeadOffice
        reportService.reconcileControlAccount(tenantId, companyId, SubledgerType.CUSTOMER, hoBranchId, toDate);
        reportService.generateAgingReport(tenantId, companyId, SubledgerType.CUSTOMER, hoBranchId, toDate);
        reportService.generateCashFlowStatement(tenantId, companyId, hoBranchId, null, fromDate, toDate, false);

        verify(voucherLineRepository).findLinesForReconciliationForHeadOffice(tenantId, companyId, receivableAccount.getId(), hoBranchId, toDate);
        verify(voucherLineRepository).findLinesForAgingForHeadOffice(tenantId, companyId, SubledgerType.CUSTOMER, receivableAccount.getId(), hoBranchId, toDate);
        verify(voucherLineRepository).findVoucherIdsWithCashOrBankForHeadOffice(tenantId, companyId, hoBranchId, fromDate, toDate);

        // Non-HO queries route to strict branch variants
        reportService.reconcileControlAccount(tenantId, companyId, SubledgerType.CUSTOMER, nonHoBranchId, toDate);
        reportService.generateAgingReport(tenantId, companyId, SubledgerType.CUSTOMER, nonHoBranchId, toDate);
        reportService.generateCashFlowStatement(tenantId, companyId, nonHoBranchId, null, fromDate, toDate, false);

        verify(voucherLineRepository).findLinesForReconciliation(tenantId, companyId, receivableAccount.getId(), nonHoBranchId, toDate);
        verify(voucherLineRepository).findLinesForAging(tenantId, companyId, SubledgerType.CUSTOMER, receivableAccount.getId(), nonHoBranchId, toDate);
        verify(voucherLineRepository).findVoucherIdsWithCashOrBank(tenantId, companyId, nonHoBranchId, fromDate, toDate);
    }
}

