package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.BankReconciliationLineResponse;
import com.erp.business.finance.dto.BankReconciliationStatementResponse;
import com.erp.business.finance.dto.BatchReconcileRequest;
import com.erp.business.finance.dto.ReconcileLineRequest;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.platform.common.exception.ValidationException;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BankReconciliationServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private JournalVoucherLineRepository voucherLineRepository;

    @InjectMocks
    private BankReconciliationServiceImpl reconciliationService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final Long accountId = 100L;
    private Account bankAccount;

    @BeforeEach
    void setUp() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        bankAccount = Account.create(
                tenantId, companyId, assetGroup, "1020", "Nabil Bank Ltd", "नबिल बैंक", true, true, "NPR", false
        );
        ReflectionTestUtils.setField(bankAccount, "id", accountId);
    }

    @Test
    @DisplayName("Throws ValidationException when account is not marked as bank or cash")
    void getStatement_nonBankCashAccount_throwsValidationException() {
        ReflectionTestUtils.setField(bankAccount, "isBankOrCash", false);
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId))
                .thenReturn(Optional.of(bankAccount));

        ValidationException ex = assertThrows(ValidationException.class, () ->
                reconciliationService.getStatement(tenantId, companyId, accountId, LocalDate.now(), null));

        assertTrue(ex.getMessage().contains("not marked as a Bank or Cash account"));
    }

    @Test
    @DisplayName("Calculates statement balance correctly with uncleared deposits and cheques")
    void getStatement_computesExpectedBankBalance() {
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId))
                .thenReturn(Optional.of(bankAccount));

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-001", JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Test voucher", "MANUAL", null
        );

        // Line 1: Deposit of 50,000 (Uncleared debit)
        JournalVoucherLine depositLine = JournalVoucherLine.ofDebit(
                1, bankAccount, new BigDecimal("50000.0000"), null, null, null, "Cheque deposit from client", "CHQ-001"
        );
        depositLine.assignScope(tenantId, companyId);
        voucher.addLine(depositLine);
        ReflectionTestUtils.setField(depositLine, "id", 1L);

        // Line 2: Cheque payment of 20,000 (Uncleared credit / unpresented cheque)
        JournalVoucherLine chequeLine = JournalVoucherLine.ofCredit(
                2, bankAccount, new BigDecimal("20000.0000"), null, null, null, "Supplier payment cheque", "CHQ-002"
        );
        chequeLine.assignScope(tenantId, companyId);
        voucher.addLine(chequeLine);
        ReflectionTestUtils.setField(chequeLine, "id", 2L);

        // Line 3: Cleared deposit of 30,000 (Debit already reconciled)
        JournalVoucherLine clearedLine = JournalVoucherLine.ofDebit(
                3, bankAccount, new BigDecimal("30000.0000"), null, null, null, "Cash deposit cleared", "DEP-001"
        );
        clearedLine.assignScope(tenantId, companyId);
        voucher.addLine(clearedLine);
        ReflectionTestUtils.setField(clearedLine, "id", 3L);
        clearedLine.markReconciled(LocalDate.now(), "TXN-999", "admin");

        LocalDate asOfDate = LocalDate.now();
        when(voucherLineRepository.findLinesForReconciliation(eq(tenantId), eq(companyId), eq(accountId), eq(asOfDate)))
                .thenReturn(List.of(depositLine, chequeLine, clearedLine));

        BankReconciliationStatementResponse statement = reconciliationService.getStatement(
                tenantId, companyId, accountId, asOfDate, null);

        assertNotNull(statement);
        assertEquals(accountId, statement.accountId());
        // GL Book balance: Opening (0) + total debits (80000) - total credits (20000) = 60,000.0000
        assertEquals(new BigDecimal("60000.0000"), statement.glBookBalance());
        // Uncleared deposits: 50,000.0000
        assertEquals(new BigDecimal("50000.0000"), statement.totalUnclearedDeposits());
        // Uncleared cheques: 20,000.0000
        assertEquals(new BigDecimal("20000.0000"), statement.totalUnclearedCheques());
        // Expected Bank Balance: GL Book (60000) - Uncleared Deposits (50000) + Uncleared Cheques (20000) = 30,000.0000
        assertEquals(new BigDecimal("30000.0000"), statement.expectedBankBalance());
        assertEquals(1, statement.unclearedDepositsCount());
        assertEquals(1, statement.unclearedChequesCount());
        assertEquals(1, statement.reconciledCount());
        assertEquals(3, statement.lines().size());
    }

    @Test
    @DisplayName("Reconciles single line successfully")
    void reconcileLine_marksLineAsReconciled() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-001", JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Test", "MANUAL", null
        );
        JournalVoucherLine line = JournalVoucherLine.ofDebit(
                1, bankAccount, new BigDecimal("50000.0000"), null, null, null, "Deposit", "DEP-01"
        );
        line.assignScope(tenantId, companyId);
        voucher.addLine(line);
        ReflectionTestUtils.setField(line, "id", 55L);

        when(voucherLineRepository.findById(55L)).thenReturn(Optional.of(line));
        when(voucherLineRepository.save(any(JournalVoucherLine.class))).thenAnswer(i -> i.getArgument(0));

        LocalDate clearDate = LocalDate.of(2024, 11, 20);
        ReconcileLineRequest req = new ReconcileLineRequest(55L, clearDate, "BANK-REF-123");
        BankReconciliationLineResponse res = reconciliationService.reconcileLine(tenantId, companyId, req, "test-user");

        assertTrue(res.isReconciled());
        assertEquals(clearDate, res.clearedAt());
        assertEquals("BANK-REF-123", res.bankReference());
        assertEquals("test-user", res.reconciledBy());
        assertNotNull(res.reconciledAt());
    }

    @Test
    @DisplayName("Unreconciles line successfully")
    void unreconcileLine_resetsReconciledFields() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-001", JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Test", "MANUAL", null
        );
        JournalVoucherLine line = JournalVoucherLine.ofDebit(
                1, bankAccount, new BigDecimal("50000.0000"), null, null, null, "Deposit", "DEP-01"
        );
        line.assignScope(tenantId, companyId);
        voucher.addLine(line);
        ReflectionTestUtils.setField(line, "id", 77L);
        line.markReconciled(LocalDate.now(), "REF-1", "user");

        when(voucherLineRepository.findById(77L)).thenReturn(Optional.of(line));
        when(voucherLineRepository.save(any(JournalVoucherLine.class))).thenAnswer(i -> i.getArgument(0));

        BankReconciliationLineResponse res = reconciliationService.unreconcileLine(tenantId, companyId, 77L, "test-user");

        assertFalse(res.isReconciled());
        assertNull(res.clearedAt());
        assertNull(res.bankReference());
        assertNull(res.reconciledBy());
        assertNull(res.reconciledAt());
    }

    @Test
    @DisplayName("Batch reconciles multiple lines")
    void batchReconcile_marksMultipleLines() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-001", JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Test", "MANUAL", null
        );
        JournalVoucherLine line1 = JournalVoucherLine.ofDebit(
                1, bankAccount, new BigDecimal("10000.0000"), null, null, null, "Deposit 1", "D1"
        );
        line1.assignScope(tenantId, companyId);
        voucher.addLine(line1);
        ReflectionTestUtils.setField(line1, "id", 101L);

        JournalVoucherLine line2 = JournalVoucherLine.ofCredit(
                2, bankAccount, new BigDecimal("5000.0000"), null, null, null, "Cheque 1", "C1"
        );
        line2.assignScope(tenantId, companyId);
        voucher.addLine(line2);
        ReflectionTestUtils.setField(line2, "id", 102L);

        when(voucherLineRepository.findById(101L)).thenReturn(Optional.of(line1));
        when(voucherLineRepository.findById(102L)).thenReturn(Optional.of(line2));
        when(voucherLineRepository.save(any(JournalVoucherLine.class))).thenAnswer(i -> i.getArgument(0));

        LocalDate clearDate = LocalDate.of(2024, 11, 22);
        BatchReconcileRequest batchReq = new BatchReconcileRequest(accountId, List.of(
                new ReconcileLineRequest(101L, clearDate, "STMT-01"),
                new ReconcileLineRequest(102L, clearDate, "STMT-02")
        ));

        List<BankReconciliationLineResponse> results = reconciliationService.batchReconcile(
                tenantId, companyId, batchReq, "approver");

        assertEquals(2, results.size());
        assertTrue(results.get(0).isReconciled());
        assertTrue(results.get(1).isReconciled());
        assertEquals("STMT-01", results.get(0).bankReference());
        assertEquals("STMT-02", results.get(1).bankReference());
    }
}
