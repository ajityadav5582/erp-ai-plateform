package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.SubledgerStatementResponse;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import org.junit.jupiter.api.BeforeEach;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeneralLedgerServiceTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private JournalVoucherLineRepository voucherLineRepository;
    @Mock
    private BranchRepository branchRepository;

    @InjectMocks
    private GeneralLedgerServiceImpl ledgerService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    private Account receivableAccount;
    private Account payableAccount;

    @BeforeEach
    void setUp() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);
        AccountGroup liabilityGroup = AccountGroup.create(tenantId, companyId, "2000", "Current Liabilities", "चालु दायित्व", AccountRootType.LIABILITY, null, 1);

        receivableAccount = Account.create(tenantId, companyId, assetGroup, "1030", "Accounts Receivable", "आसामी", false, false, "NPR", true);
        payableAccount = Account.create(tenantId, companyId, liabilityGroup, "2010", "Accounts Payable", "साहु", false, false, "NPR", true);

        ReflectionTestUtils.setField(receivableAccount, "id", 1030L);
        ReflectionTestUtils.setField(payableAccount, "id", 2010L);
    }

    @Test
    @DisplayName("getAccountLedger throws ValidationException when fromDate is after toDate")
    void getAccountLedger_reversedDates_throwsValidationException() {
        LocalDate fromDate = LocalDate.of(2024, 8, 15);
        LocalDate toDate = LocalDate.of(2024, 8, 10);

        ValidationException ex = assertThrows(ValidationException.class, () ->
                ledgerService.getAccountLedger(tenantId, companyId, 101L, fromDate, toDate));

        assertTrue(ex.getMessage().contains("cannot be after To date"));
        assertTrue(ex.getMessage().contains("सुरु मिति"));
    }

    @Test
    @DisplayName("getSubledgerStatement calculates customer statement with opening balance and running balances")
    void getSubledgerStatement_customer_computesRunningBalances() {
        Long customerId = 55L;
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1030L))
                .thenReturn(Optional.of(receivableAccount));

        // Prior totals before 2024-08-01: Debit 12,000, Credit 4,000 => Net opening 8,000 Dr
        when(voucherLineRepository.sumSubledgerTotalsBeforeDate(
                tenantId, companyId, SubledgerType.CUSTOMER, customerId, 1030L, null, fromDate))
                .thenReturn(List.<Object[]>of(new Object[]{new BigDecimal("12000.00"), new BigDecimal("4000.00")}));

        // Transactions in August:
        // JV-1: 2024-08-05 Tax Invoice Dr 5,000 (running: 8,000 + 5,000 = 13,000)
        // JV-2: 2024-08-15 Receipt Cr 6,000 (running: 13,000 - 6,000 = 7,000)
        JournalVoucher v1 = JournalVoucher.createDraft(
                tenantId, companyId, "SV-202408-001", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 5),
                null, null, "Invoice", "SALES", "INV-101");
        ReflectionTestUtils.setField(v1, "id", 1L);
        JournalVoucherLine l1 = JournalVoucherLine.ofDebit(
                1, receivableAccount, new BigDecimal("5000.00"), SubledgerType.CUSTOMER, customerId, "Sita Traders", "Tax Invoice INV-101", "INV-101");
        v1.addLine(l1);

        JournalVoucher v2 = JournalVoucher.createDraft(
                tenantId, companyId, "RV-202408-001", JournalVoucherType.RECEIPT, LocalDate.of(2024, 8, 15),
                null, null, "Receipt", "SALES", "RCT-201");
        ReflectionTestUtils.setField(v2, "id", 2L);
        JournalVoucherLine l2 = JournalVoucherLine.ofCredit(
                1, receivableAccount, new BigDecimal("6000.00"), SubledgerType.CUSTOMER, customerId, "Sita Traders", "Payment Received", "RCT-201");
        v2.addLine(l2);

        when(voucherLineRepository.findSubledgerLines(
                tenantId, companyId, SubledgerType.CUSTOMER, customerId, 1030L, null, fromDate, toDate))
                .thenReturn(List.of(l1, l2));

        SubledgerStatementResponse statement = ledgerService.getSubledgerStatement(
                tenantId, companyId, SubledgerType.CUSTOMER, customerId, 1030L, null, fromDate, toDate);

        assertNotNull(statement);
        assertEquals(SubledgerType.CUSTOMER, statement.subledgerType());
        assertEquals(customerId, statement.subledgerId());
        assertEquals("Sita Traders", statement.subledgerName());
        assertEquals(new BigDecimal("8000.0000"), statement.openingBalance());
        assertEquals(new BigDecimal("5000.0000"), statement.totalDebit());
        assertEquals(new BigDecimal("6000.0000"), statement.totalCredit());
        assertEquals(new BigDecimal("7000.0000"), statement.closingBalance());
        assertEquals(2, statement.entries().size());

        assertEquals(new BigDecimal("13000.0000"), statement.entries().get(0).runningBalance());
        assertEquals(new BigDecimal("7000.0000"), statement.entries().get(1).runningBalance());
    }

    @Test
    @DisplayName("getSubledgerStatement calculates supplier statement with credit-normal balances")
    void getSubledgerStatement_supplier_computesCreditNormalBalances() {
        Long supplierId = 88L;
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2010L))
                .thenReturn(Optional.of(payableAccount));

        // Prior totals: Debit 5,000 (payments), Credit 20,000 (bills) => Net opening 15,000 Cr
        when(voucherLineRepository.sumSubledgerTotalsBeforeDate(
                tenantId, companyId, SubledgerType.SUPPLIER, supplierId, 2010L, null, fromDate))
                .thenReturn(List.<Object[]>of(new Object[]{new BigDecimal("5000.00"), new BigDecimal("20000.00")}));

        // Transactions in August:
        // Bill: 2024-08-10 Cr 10,000 (running: 15,000 + 10,000 = 25,000 Cr)
        // Payment: 2024-08-20 Dr 8,000 (running: 25,000 - 8,000 = 17,000 Cr)
        JournalVoucher v1 = JournalVoucher.createDraft(
                tenantId, companyId, "PV-202408-001", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 10),
                null, null, "Purchase Bill", "PROCUREMENT", "BILL-501");
        ReflectionTestUtils.setField(v1, "id", 10L);
        JournalVoucherLine l1 = JournalVoucherLine.ofCredit(
                1, payableAccount, new BigDecimal("10000.00"), SubledgerType.SUPPLIER, supplierId, "Himalayan Suppliers", "Raw Material Bill", "BILL-501");
        v1.addLine(l1);

        JournalVoucher v2 = JournalVoucher.createDraft(
                tenantId, companyId, "PV-202408-002", JournalVoucherType.PAYMENT, LocalDate.of(2024, 8, 20),
                null, null, "Payment Voucher", "PROCUREMENT", "PAY-801");
        ReflectionTestUtils.setField(v2, "id", 11L);
        JournalVoucherLine l2 = JournalVoucherLine.ofDebit(
                1, payableAccount, new BigDecimal("8000.00"), SubledgerType.SUPPLIER, supplierId, "Himalayan Suppliers", "Cheque Payment", "PAY-801");
        v2.addLine(l2);

        when(voucherLineRepository.findSubledgerLines(
                tenantId, companyId, SubledgerType.SUPPLIER, supplierId, 2010L, null, fromDate, toDate))
                .thenReturn(List.of(l1, l2));

        SubledgerStatementResponse statement = ledgerService.getSubledgerStatement(
                tenantId, companyId, SubledgerType.SUPPLIER, supplierId, 2010L, null, fromDate, toDate);

        assertNotNull(statement);
        assertEquals(SubledgerType.SUPPLIER, statement.subledgerType());
        assertEquals("Himalayan Suppliers", statement.subledgerName());
        assertEquals(new BigDecimal("15000.0000"), statement.openingBalance());
        assertEquals(new BigDecimal("8000.0000"), statement.totalDebit());
        assertEquals(new BigDecimal("10000.0000"), statement.totalCredit());
        assertEquals(new BigDecimal("17000.0000"), statement.closingBalance());
        assertEquals(2, statement.entries().size());
        assertEquals(new BigDecimal("25000.0000"), statement.entries().get(0).runningBalance());
        assertEquals(new BigDecimal("17000.0000"), statement.entries().get(1).runningBalance());
    }

    @Test
    @DisplayName("getSubledgerStatement throws ValidationException when subledger type or id is missing")
    void getSubledgerStatement_missingParty_throwsValidationException() {
        assertThrows(ValidationException.class, () ->
                ledgerService.getSubledgerStatement(tenantId, companyId, null, 1L, null, null, null, null));

        assertThrows(ValidationException.class, () ->
                ledgerService.getSubledgerStatement(tenantId, companyId, SubledgerType.CUSTOMER, null, null, null, null, null));
    }

    @Test
    @DisplayName("getAccountLedger with branchId queries branch-specific lines and sets branchId in response")
    void getAccountLedger_branchFiltered_queriesBranchLines() {
        Long branchId = 3L;
        LocalDate fromDate = LocalDate.of(2024, 8, 1);
        LocalDate toDate = LocalDate.of(2024, 8, 31);

        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1030L))
                .thenReturn(Optional.of(receivableAccount));

        when(voucherLineRepository.sumTotalsBeforeDate(tenantId, companyId, 1030L, branchId, fromDate))
                .thenReturn(List.<Object[]>of(new Object[]{new BigDecimal("5000.00"), BigDecimal.ZERO}));

        JournalVoucher v1 = JournalVoucher.createDraft(
                tenantId, companyId, "SV-BR3-001", JournalVoucherType.JOURNAL, LocalDate.of(2024, 8, 5),
                null, branchId, "Branch 3 sale", "SALES", "INV-B3");
        ReflectionTestUtils.setField(v1, "id", 101L);
        JournalVoucherLine l1 = JournalVoucherLine.ofDebit(
                1, receivableAccount, new BigDecimal("2500.00"), SubledgerType.CUSTOMER, 10L, "Customer B3", "Sale", "INV-B3");
        v1.addLine(l1);

        when(voucherLineRepository.findLedgerLines(tenantId, companyId, 1030L, branchId, fromDate, toDate))
                .thenReturn(List.of(l1));

        var response = ledgerService.getAccountLedger(tenantId, companyId, 1030L, branchId, fromDate, toDate);

        assertNotNull(response);
        assertEquals(branchId, response.branchId());
        assertEquals(new BigDecimal("5000.0000"), response.openingBalance());
        assertEquals(new BigDecimal("2500.0000"), response.totalDebit());
        assertEquals(new BigDecimal("7500.0000"), response.closingBalance());
        assertEquals(1, response.entries().size());
    }

    @Test
    @DisplayName("getAccountLedger for Head Office includes null-branch SV and COG vouchers alongside HO-scoped POS vouchers")
    void getAccountLedger_headOfficeIncludesNullBranchVouchers() {
        Long hoBranchId = 5L;
        LocalDate fromDate = LocalDate.of(2027, 1, 1);
        LocalDate toDate = LocalDate.of(2027, 1, 2);

        ledgerService.setBranchRepository(branchRepository);
        Branch hoBranch = Branch.builder()
                .branchCode("HO")
                .branchName("Head Office")
                .isHeadOffice(true)
                .status(BranchStatus.ACTIVE)
                .build();
        ReflectionTestUtils.setField(hoBranch, "id", hoBranchId);

        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        Account vatOutput = Account.create(tenantId, companyId, liabGroup, "2030", "VAT Output 13%", "बिक्री भ्याट", false, false, "NPR", true);
        ReflectionTestUtils.setField(vatOutput, "id", 2030L);

        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2030L))
                .thenReturn(Optional.of(vatOutput));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, hoBranchId))
                .thenReturn(Optional.of(hoBranch));
        when(voucherLineRepository.sumTotalsBeforeDateForHeadOffice(tenantId, companyId, 2030L, hoBranchId, fromDate))
                .thenReturn(List.of());

        JournalVoucher sv = JournalVoucher.createDraft(
                tenantId, companyId, "SV-2083-84-000004", JournalVoucherType.JOURNAL, LocalDate.of(2027, 1, 1),
                83L, null, "Sales Invoice SL000001-HO-083/84", "SALES", "SL000001-HO-083/84");
        ReflectionTestUtils.setField(sv, "id", 4L);
        JournalVoucherLine svVat = JournalVoucherLine.ofCredit(
                3, vatOutput, new BigDecimal("97.50"), SubledgerType.NONE, null, null,
                "13% Output VAT", "SL000001-HO-083/84");
        sv.addLine(svVat);

        JournalVoucher pos = JournalVoucher.createDraft(
                tenantId, companyId, "POS-2083-84-000005", JournalVoucherType.RECEIPT, LocalDate.of(2027, 1, 2),
                83L, hoBranchId, "POS Retail Sale POS000001-HO-083/84", "POS", "POS000001-HO-083/84");
        ReflectionTestUtils.setField(pos, "id", 5L);
        JournalVoucherLine posVat = JournalVoucherLine.ofCredit(
                3, vatOutput, new BigDecimal("39.00"), SubledgerType.NONE, null, null,
                "13% Output VAT", "POS000001-HO-083/84");
        pos.addLine(posVat);

        when(voucherLineRepository.findLedgerLinesForHeadOffice(tenantId, companyId, 2030L, hoBranchId, fromDate, toDate))
                .thenReturn(List.of(svVat, posVat));

        var response = ledgerService.getAccountLedger(tenantId, companyId, 2030L, hoBranchId, fromDate, toDate);

        assertNotNull(response);
        assertEquals(new BigDecimal("136.5000"), response.totalCredit());
        assertEquals(new BigDecimal("136.5000"), response.closingBalance());
        assertEquals(2, response.entries().size());
    }
}

