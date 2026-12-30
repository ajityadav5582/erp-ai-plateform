package com.erp.business.finance.application.loan;

import com.erp.business.finance.application.loan.dto.BookYearEndInterestRequest;
import com.erp.business.finance.application.loan.dto.ChangeLoanRateRequest;
import com.erp.business.finance.application.loan.dto.CreateLoanRequest;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanListResponse;
import com.erp.business.finance.application.loan.dto.LoanPaymentResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import com.erp.business.finance.application.loan.dto.RecordLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.UpdateLoanRequest;
import com.erp.business.finance.application.loan.dto.YearEndInterestPreviewResponse;
import com.erp.business.finance.domain.loan.LoanYearEndAccrual;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.LenderType;
import com.erp.business.finance.domain.loan.Loan;
import com.erp.business.finance.domain.loan.LoanPayment;
import com.erp.business.finance.domain.loan.LoanPaymentStatus;
import com.erp.business.finance.domain.loan.LoanPaymentType;
import com.erp.business.finance.domain.loan.LoanRateHistory;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.interfaces.rest.loan.LoanController;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.finance.LoanPurchaseBillPort;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.platform.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanServiceTest {

    @Mock private LoanRepository loanRepository;
    @Mock private LoanRateHistoryRepository rateHistoryRepository;
    @Mock private LoanPaymentRepository paymentRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;
    @Mock private LoanVoucherPort loanVoucherPort;
    @Mock private LoanPurchaseBillPort loanPurchaseBillPort;
    @Mock private LoanYearEndAccrualRepository yearEndAccrualRepository;
    @Mock private BusinessContextAccessor contextAccessor;

    private LoanServiceImpl service;
    private BranchScopeGuard branchScopeGuard;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final AtomicLong seq = new AtomicLong(100L);

    @BeforeEach
    void setUp() {
        BranchContext.clear();
        branchScopeGuard = new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator);
        service = new LoanServiceImpl(
                loanRepository,
                rateHistoryRepository,
                paymentRepository,
                companyRepository,
                fiscalYearRepository,
                documentNumberService
        );
        service.setBranchScopeGuard(branchScopeGuard);
        service.setLoanVoucherPort(loanVoucherPort);
        service.setLoanPurchaseBillPort(loanPurchaseBillPort);
        service.setYearEndAccrualRepository(yearEndAccrualRepository);

        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> {
            Loan l = inv.getArgument(0);
            if (l.getId() == null) {
                ReflectionTestUtils.setField(l, "id", seq.incrementAndGet());
            }
            return l;
        });
        when(rateHistoryRepository.save(any(LoanRateHistory.class))).thenAnswer(inv -> {
            LoanRateHistory h = inv.getArgument(0);
            if (h.getId() == null) {
                ReflectionTestUtils.setField(h, "id", seq.incrementAndGet());
            }
            return h;
        });
        when(paymentRepository.save(any(LoanPayment.class))).thenAnswer(inv -> {
            LoanPayment p = inv.getArgument(0);
            if (p.getId() == null) {
                ReflectionTestUtils.setField(p, "id", seq.incrementAndGet());
            }
            return p;
        });
        when(paymentRepository.countByTenantIdAndCompanyIdAndLoanIdAndPaymentTypeAndStatus(
                anyLong(), anyLong(), anyLong(), any(LoanPaymentType.class), any(LoanPaymentStatus.class)))
                .thenReturn(0L);
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), any(), eq("LOAN"), anyString(), anyString()))
                .thenAnswer(inv -> "LN-2082-83-000001");
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), eq(0L), eq("LOAN_PAYMENT"), eq("ALL"), eq("LP-"), eq(1)))
                .thenAnswer(inv -> "LP-1");
        when(loanVoucherPort.postDisbursementVoucher(any(Loan.class), any(), anyString()))
                .thenReturn(Optional.of(2310L));

        BranchContext.setScope(new BranchContext.BranchScope(1L, Set.of(1L, 2L), false));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    // --- Phase 1 Tests ---

    @Test
    @DisplayName("Phase 1: BANK and BFI lenders default to withholdTdsOnInterest = false (0.00%)")
    void bankAndBfiLendersDefaultToNoTdsWithholding() {
        CreateLoanRequest bankReq = baseRequest(LenderType.BANK, DisbursementMode.BANK_CASH, LocalDate.of(2026, 2, 1));
        LoanResponse bankRes = service.createLoan(tenantId, companyId, bankReq, "admin");

        assertThat(bankRes.withholdTdsOnInterest()).isFalse();
        assertThat(bankRes.tdsRate()).isEqualByComparingTo("0.00");
        assertThat(bankRes.annualInterestRate()).isEqualByComparingTo("11.5000");
        assertThat(bankRes.emiAmount()).isEqualByComparingTo("21992.61");
        assertThat(bankRes.ledgerAccountId()).isEqualTo(2310L);

        CreateLoanRequest bfiReq = baseRequest(LenderType.BFI, DisbursementMode.BANK_CASH, LocalDate.of(2026, 2, 1));
        LoanResponse bfiRes = service.createLoan(tenantId, companyId, bfiReq, "admin");
        assertThat(bfiRes.withholdTdsOnInterest()).isFalse();
        assertThat(bfiRes.tdsRate()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Phase 1: PERSON, COMPANY, and OWNER lenders default to withholdTdsOnInterest = true (15.00%)")
    void nonBankLendersDefaultToFifteenPercentTdsWithholding() {
        for (LenderType type : List.of(LenderType.PERSON, LenderType.COMPANY, LenderType.OWNER)) {
            CreateLoanRequest req = baseRequest(type, DisbursementMode.BANK_CASH, LocalDate.of(2026, 2, 1));
            LoanResponse res = service.createLoan(tenantId, companyId, req, "admin");

            assertThat(res.withholdTdsOnInterest()).isTrue();
            assertThat(res.tdsRate()).isEqualByComparingTo("15.00");
        }
    }

    @Test
    @DisplayName("Phase 1: BANK_CASH loan with disbursement_date <= books_lock_date is rejected with 409 Conflict")
    void bankCashLoanOnOrBeforeBooksLockDateRejectedWith409Conflict() throws Exception {
        Company company = Company.create(tenantId, "TEST", "Test Company");
        company.updateBooksLockDate(LocalDate.of(2026, 3, 31));
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        CreateLoanRequest lockedReq = baseRequest(LenderType.BANK, DisbursementMode.BANK_CASH, LocalDate.of(2026, 3, 31));
        assertThatThrownBy(() -> service.createLoan(tenantId, companyId, lockedReq, "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("books lock date");

        when(contextAccessor.getTenantId()).thenReturn(tenantId);
        when(contextAccessor.getCompanyId()).thenReturn(companyId);
        when(contextAccessor.getUserId()).thenReturn("admin");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new LoanController(service, contextAccessor))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        String body = """
                {
                  "lenderType": "BANK",
                  "lenderName": "Nabil Bank",
                  "loanType": "TERM_EMI",
                  "disbursementMode": "BANK_CASH",
                  "principalAmount": 1000000.00,
                  "baseRate": 8.50,
                  "premiumRate": 3.00,
                  "tenureMonths": 60,
                  "disbursementDate": "2026-03-31"
                }
                """;

        mockMvc.perform(post("/api/v1/finance/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Phase 1: Branch-scoped GET /api/v1/finance/loans returns only loans belonging to active branch")
    void listLoansEnforcesBranchScoping() {
        BranchContext.setScope(new BranchContext.BranchScope(1L, Set.of(1L), false));

        Loan branch1Loan = sampleTermLoan(101L, LenderType.BANK, false, BigDecimal.ZERO, new BigDecimal("1000000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, 1L))
                .thenReturn(List.of(branch1Loan));

        LoanListResponse response = service.listLoans(tenantId, companyId, null, null, null);

        verify(loanRepository).findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, 1L);
        assertThat(response.loans()).hasSize(1);
        assertThat(response.loans().get(0).branchId()).isEqualTo(1L);
    }

    // --- Phase 2 Tests ---

    @Test
    @DisplayName("Phase 2 (1): INSTALMENT payment on PERSON loan (15% TDS) posts balanced voucher and updates outstandingPrincipal")
    void instalmentPaymentOnPersonLoanWith15PercentTdsPostsBalancedVoucherAndUpdatesOutstanding() {
        Loan personLoan = sampleTermLoan(201L, LenderType.PERSON, true, new BigDecimal("15.00"), new BigDecimal("500000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 201L))
                .thenReturn(Optional.of(personLoan));

        // Wire real FinanceLoanVoucherAdapter to verify exact balanced GL lines
        AccountRepository accountRepo = mock(AccountRepository.class);
        AccountGroupRepository groupRepo = mock(AccountGroupRepository.class);
        CompanyFinanceConfigRepository configRepo = mock(CompanyFinanceConfigRepository.class);
        JournalVoucherRepository voucherRepo = mock(JournalVoucherRepository.class);
        DocumentNumberService docNum = mock(DocumentNumberService.class);

        AccountGroup liabGrp = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        AccountGroup assetGrp = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        AccountGroup expGrp = AccountGroup.create(tenantId, companyId, "6000", "Expenses", "खर्च", AccountRootType.EXPENSE, null, 6);

        Account loanLiability = Account.create(tenantId, companyId, liabGrp, "2310", "Long-Term Loans", "ऋण", AccountClassification.LONG_TERM_BORROWING, false, false, "NPR", true);
        Account bankAcc = Account.create(tenantId, companyId, assetGrp, "1020", "Bank Account", "बैंक", AccountClassification.BANK, true, true, "NPR", true);
        Account interestExp = Account.create(tenantId, companyId, expGrp, "6061", "Interest Expense", "ब्याज खर्च", AccountClassification.FINANCIAL_EXPENSE, false, false, "NPR", true);
        Account tdsPayable = Account.create(tenantId, companyId, liabGrp, "2050", "TDS Payable", "कट्टी कर", AccountClassification.TDS_PAYABLE, false, false, "NPR", true);
        ReflectionTestUtils.setField(loanLiability, "id", 2310L);
        ReflectionTestUtils.setField(bankAcc, "id", 1020L);
        ReflectionTestUtils.setField(interestExp, "id", 6061L);
        ReflectionTestUtils.setField(tdsPayable, "id", 2050L);

        when(accountRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2310L)).thenReturn(Optional.of(loanLiability));
        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2310")).thenReturn(Optional.of(loanLiability));
        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1020")).thenReturn(Optional.of(bankAcc));
        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6061")).thenReturn(Optional.of(interestExp));
        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2050")).thenReturn(Optional.of(tdsPayable));
        when(docNum.nextNumber(eq(tenantId), eq(companyId), any(), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("PV-2082-83-000001");
        when(voucherRepo.save(any(JournalVoucher.class))).thenAnswer(inv -> {
            JournalVoucher v = inv.getArgument(0);
            ReflectionTestUtils.setField(v, "id", 9001L);
            return v;
        });

        FinanceLoanVoucherAdapter realVoucherAdapter = new FinanceLoanVoucherAdapter(
                accountRepo, groupRepo, configRepo, voucherRepo, fiscalYearRepository, docNum);
        service.setLoanVoucherPort(realVoucherAdapter);

        RecordLoanPaymentRequest req = new RecordLoanPaymentRequest(
                LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 4, 15),
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                BigDecimal.ZERO,
                null,
                "CHQ-991"
        );

        LoanPaymentResponse paymentRes = service.recordPayment(tenantId, companyId, 201L, req, "accountant");

        assertThat(paymentRes.paymentNumber()).isEqualTo("LP-1");
        assertThat(paymentRes.tdsAmount()).isEqualByComparingTo("750.00"); // 15% of 5000
        assertThat(paymentRes.netAmountPaid()).isEqualByComparingTo("14250.00"); // 10000 + 5000 - 750
        assertThat(paymentRes.voucherId()).isEqualTo(9001L);
        assertThat(personLoan.getOutstandingPrincipal()).isEqualByComparingTo("490000.00");

        ArgumentCaptor<JournalVoucher> voucherCaptor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepo).save(voucherCaptor.capture());
        JournalVoucher postedVoucher = voucherCaptor.getValue();
        assertThat(postedVoucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(postedVoucher.getTotalDebit()).isEqualByComparingTo("15000.0000");
        assertThat(postedVoucher.getTotalCredit()).isEqualByComparingTo("15000.0000");
        assertThat(postedVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("2310") && l.getDebitAmount().compareTo(new BigDecimal("10000.00")) == 0);
        assertThat(postedVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("6061") && l.getDebitAmount().compareTo(new BigDecimal("5000.00")) == 0);
        assertThat(postedVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("2050") && l.getCreditAmount().compareTo(new BigDecimal("750.00")) == 0);
        assertThat(postedVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("1020") && l.getCreditAmount().compareTo(new BigDecimal("14250.00")) == 0);
    }

    @Test
    @DisplayName("Phase 2 (2): INTEREST_ADDED on OVERDRAFT increases outstandingPrincipal")
    void interestAddedOnOverdraftIncreasesOutstandingPrincipal() {
        Loan odLoan = Loan.create(
                tenantId, companyId, 1L, 1L, "LN-OD-001",
                LenderType.BANK, "Nabil Bank", null,
                LoanType.OVERDRAFT, DisbursementMode.BANK_CASH, 2150L, null,
                new BigDecimal("200000.00"), new BigDecimal("200000.00"), new BigDecimal("500000.00"),
                BigDecimal.ZERO, new BigDecimal("8.50"), new BigDecimal("2.50"), new BigDecimal("11.00"),
                0, 0, LocalDate.of(2026, 2, 1), null,
                BigDecimal.ZERO, false, BigDecimal.ZERO, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(odLoan, "id", 202L);
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 202L))
                .thenReturn(Optional.of(odLoan));

        LoanPaymentResponse res = service.recordPayment(tenantId, companyId, 202L,
                new RecordLoanPaymentRequest(
                        LoanPaymentType.INTEREST_ADDED,
                        LocalDate.of(2026, 4, 1),
                        BigDecimal.ZERO,
                        new BigDecimal("1850.00"),
                        BigDecimal.ZERO,
                        null,
                        null
                ), "admin");

        assertThat(res.netAmountPaid()).isEqualByComparingTo("0.00");
        assertThat(odLoan.getOutstandingPrincipal()).isEqualByComparingTo("201850.00");
    }

    @Test
    @DisplayName("Phase 2 (3): Cancelling a payment with tdsDeposited == true or paymentDate <= booksLockDate fails with 409 Conflict")
    void cancelPaymentRejectsTdsDepositedOrLockedDateWith409Conflict() {
        Loan loan = sampleTermLoan(203L, LenderType.PERSON, true, new BigDecimal("15.00"), new BigDecimal("490000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 203L))
                .thenReturn(Optional.of(loan));

        LoanPayment tdsDepositedPayment = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 203L, "LP-1", LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 4, 15), new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                BigDecimal.ZERO, new BigDecimal("750.00"), new BigDecimal("14250.00"),
                1020L, null, 9001L, "admin"
        );
        ReflectionTestUtils.setField(tdsDepositedPayment, "id", 301L);
        tdsDepositedPayment.setTdsDeposited(true);
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdAndId(tenantId, companyId, 203L, 301L))
                .thenReturn(Optional.of(tdsDepositedPayment));

        assertThatThrownBy(() -> service.cancelPayment(tenantId, companyId, 203L, 301L, "Error", "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("TDS has already been deposited");

        // Now test paymentDate <= booksLockDate
        LoanPayment lockedPayment = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 203L, "LP-2", LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 3, 25), new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                BigDecimal.ZERO, new BigDecimal("750.00"), new BigDecimal("14250.00"),
                1020L, null, 9002L, "admin"
        );
        ReflectionTestUtils.setField(lockedPayment, "id", 302L);
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdAndId(tenantId, companyId, 203L, 302L))
                .thenReturn(Optional.of(lockedPayment));

        Company company = Company.create(tenantId, "TEST", "Test Co");
        company.updateBooksLockDate(LocalDate.of(2026, 3, 31));
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> service.cancelPayment(tenantId, companyId, 203L, 302L, "Error", "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("books lock date");

        // Valid cancellation after lock date restores outstandingPrincipal & marks CANCELLED
        LoanPayment validPayment = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 203L, "LP-3", LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 4, 15), new BigDecimal("10000.00"), new BigDecimal("5000.00"),
                BigDecimal.ZERO, new BigDecimal("750.00"), new BigDecimal("14250.00"),
                1020L, null, 9003L, "admin"
        );
        ReflectionTestUtils.setField(validPayment, "id", 303L);
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdAndId(tenantId, companyId, 203L, 303L))
                .thenReturn(Optional.of(validPayment));

        LoanPaymentResponse cancelledRes = service.cancelPayment(tenantId, companyId, 203L, 303L, "Bounced", "admin");
        assertThat(cancelledRes.status()).isEqualTo(LoanPaymentStatus.CANCELLED);
        assertThat(loan.getOutstandingPrincipal()).isEqualByComparingTo("500000.00");
        verify(loanVoucherPort).postPaymentReversalVoucher(eq(loan), eq(validPayment), eq("Bounced"), eq("admin"));
    }

    @Test
    @DisplayName("Phase 2 (4): change-rate inserts loan_rate_history and updates emiAmount for remaining balance/months")
    void changeRateInsertsRateHistoryAndRecalculatesEmi() {
        Loan loan = sampleTermLoan(204L, LenderType.BANK, false, BigDecimal.ZERO, new BigDecimal("900000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 204L))
                .thenReturn(Optional.of(loan));
        when(paymentRepository.countByTenantIdAndCompanyIdAndLoanIdAndPaymentTypeAndStatus(
                tenantId, companyId, 204L, LoanPaymentType.INSTALMENT, LoanPaymentStatus.POSTED))
                .thenReturn(12L); // 48 months remaining of 60

        LoanDetailResponse detail = service.changeRate(
                tenantId, companyId, 204L,
                new ChangeLoanRateRequest(
                        LocalDate.of(2026, 5, 1),
                        new BigDecimal("9.5000"),
                        new BigDecimal("3.0000"),
                        null,
                        "NRB base rate hike"
                ),
                "cfo"
        );

        assertThat(detail.loan().baseRate()).isEqualByComparingTo("9.5000");
        assertThat(detail.loan().premiumRate()).isEqualByComparingTo("3.0000");
        assertThat(detail.loan().annualInterestRate()).isEqualByComparingTo("12.5000");
        // Remaining 900,000 @ 12.50% for 48 months => 23,922.00
        assertThat(detail.loan().emiAmount()).isEqualByComparingTo("23922.00");
        verify(rateHistoryRepository).save(any(LoanRateHistory.class));
    }

    @Test
    @DisplayName("Phase 2 (5): close fails with 409 Conflict while outstandingPrincipal > 0, succeeds when 0.00")
    void closeFailsWhileOutstandingPositiveAndSucceedsWhenZero() {
        Loan loanWithBalance = sampleTermLoan(205L, LenderType.BANK, false, BigDecimal.ZERO, new BigDecimal("1000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 205L))
                .thenReturn(Optional.of(loanWithBalance));

        assertThatThrownBy(() -> service.closeLoan(tenantId, companyId, 205L, "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("outstanding principal");

        Loan zeroBalanceLoan = sampleTermLoan(206L, LenderType.BANK, false, BigDecimal.ZERO, BigDecimal.ZERO);
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 206L))
                .thenReturn(Optional.of(zeroBalanceLoan));

        LoanResponse closed = service.closeLoan(tenantId, companyId, 206L, "admin");
        assertThat(closed.status()).isEqualTo(LoanStatus.CLOSED);
    }

    @Test
    @DisplayName("Phase 2: STRAIGHT_TO_SUPPLIER loan settles linked PurchaseBill via LoanPurchaseBillPort")
    void straightToSupplierLoanSettlesLinkedPurchaseBill() {
        CreateLoanRequest req = new CreateLoanRequest(
                1L, null, null, LenderType.BANK, "Nabil Bank", null,
                LoanType.HIRE_PURCHASE, DisbursementMode.STRAIGHT_TO_SUPPLIER,
                null, null, 777L,
                new BigDecimal("1500000.00"), null, null, BigDecimal.ZERO,
                new BigDecimal("8.50"), new BigDecimal("3.00"), null,
                48, 0, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1),
                null, null, null, "NPR", null
        );

        service.createLoan(tenantId, companyId, req, "admin");

        verify(loanPurchaseBillPort).settlePurchaseBillByLoan(
                eq(tenantId), eq(companyId), eq(777L), eq(new BigDecimal("1500000.00")), anyString());
    }

    // --- Phase 3 Tests ---

    @Test
    @DisplayName("Phase 3 (1): Year-end accrual calculates exact Actual/365 day-count interest from last payment date (or disbursementDate) to Ashadh end")
    void yearEndAccrualCalculatesExactDayCountInterest() {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "FY 2082/83", "2082/83", "2082-04-01", "2083-03-31",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 82L))
                .thenReturn(Optional.of(fy));

        // Loan A: 365,000 @ 10.00% with last INSTALMENT on 2026-06-15 -> 30 days to 2026-07-15 => 3,000.00
        Loan loanA = Loan.create(
                tenantId, companyId, 1L, 82L, "LN-YE-A",
                LenderType.BANK, "Nabil Bank", null,
                LoanType.TERM_EMI, DisbursementMode.BANK_CASH, 2310L, null,
                new BigDecimal("500000.00"), new BigDecimal("365000.00"), null, BigDecimal.ZERO,
                new BigDecimal("7.00"), new BigDecimal("3.00"), new BigDecimal("10.00"),
                60, 0, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1),
                new BigDecimal("10623.52"), false, BigDecimal.ZERO, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(loanA, "id", 501L);

        LoanPayment lastPayA = LoanPayment.create(
                tenantId, companyId, 1L, 82L, 501L, "LP-10", LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 6, 15), new BigDecimal("6000.00"), new BigDecimal("3000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("9000.00"),
                1020L, null, 8001L, "admin"
        );

        // Loan B: 730,000 @ 10.00%, no payments yet, disbursed 2026-07-05 -> 10 days to 2026-07-15 => 2,000.00
        Loan loanB = Loan.create(
                tenantId, companyId, 1L, 82L, "LN-YE-B",
                LenderType.BANK, "Global IME", null,
                LoanType.OVERDRAFT, DisbursementMode.BANK_CASH, 2150L, null,
                new BigDecimal("730000.00"), new BigDecimal("730000.00"), new BigDecimal("1000000.00"), BigDecimal.ZERO,
                new BigDecimal("7.00"), new BigDecimal("3.00"), new BigDecimal("10.00"),
                0, 0, LocalDate.of(2026, 7, 5), null,
                BigDecimal.ZERO, false, BigDecimal.ZERO, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(loanB, "id", 502L);

        when(loanRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, 1L))
                .thenReturn(List.of(loanA, loanB));
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(tenantId, companyId, 501L))
                .thenReturn(List.of(lastPayA));
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(tenantId, companyId, 502L))
                .thenReturn(List.of());
        when(yearEndAccrualRepository.findByTenantIdAndCompanyIdAndFiscalYearId(tenantId, companyId, 82L))
                .thenReturn(List.of());

        YearEndInterestPreviewResponse preview = service.getYearEndInterestPreview(tenantId, companyId, null, 82L);

        assertThat(preview.periodEndDate()).isEqualTo(LocalDate.of(2026, 7, 15));
        assertThat(preview.reversalDate()).isEqualTo(LocalDate.of(2026, 7, 16));
        assertThat(preview.totalAccruedInterest()).isEqualByComparingTo("5000.00");
        assertThat(preview.pendingCount()).isEqualTo(2);
        assertThat(preview.bookedCount()).isEqualTo(0);

        assertThat(preview.items().get(0).fromDate()).isEqualTo(LocalDate.of(2026, 6, 15));
        assertThat(preview.items().get(0).daysAccrued()).isEqualTo(30L);
        assertThat(preview.items().get(0).accruedInterest()).isEqualByComparingTo("3000.00");

        assertThat(preview.items().get(1).fromDate()).isEqualTo(LocalDate.of(2026, 7, 5));
        assertThat(preview.items().get(1).daysAccrued()).isEqualTo(10L);
        assertThat(preview.items().get(1).accruedInterest()).isEqualByComparingTo("2000.00");
    }

    @Test
    @DisplayName("Phase 3 (2): book posts balanced Ashadh accrual and 1 Shrawan reversal, and rejects duplicate with 409 Conflict")
    void bookYearEndInterestPostsBalancedAccrualAndReversalAndRejectsDuplicate() {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "FY 2082/83", "2082/83", "2082-04-01", "2083-03-31",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);

        CompanyFiscalYear nextFy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 2,
                "FY 2083/84", "2083/84", "2083-04-01", "2084-03-31",
                LocalDate.of(2026, 7, 16), LocalDate.of(2027, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(nextFy, "id", 83L);

        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 82L))
                .thenReturn(Optional.of(fy));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of(nextFy, fy));

        Loan loan = Loan.create(
                tenantId, companyId, 1L, 82L, "LN-YE-1",
                LenderType.BANK, "Nabil Bank", null,
                LoanType.TERM_EMI, DisbursementMode.BANK_CASH, 2310L, null,
                new BigDecimal("365000.00"), new BigDecimal("365000.00"), null, BigDecimal.ZERO,
                new BigDecimal("7.00"), new BigDecimal("3.00"), new BigDecimal("10.00"),
                60, 0, LocalDate.of(2026, 6, 15), LocalDate.of(2026, 7, 15),
                new BigDecimal("7755.17"), false, BigDecimal.ZERO, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(loan, "id", 503L);

        when(loanRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, 1L))
                .thenReturn(List.of(loan));
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(tenantId, companyId, 503L))
                .thenReturn(List.of());

        // Wire real FinanceLoanVoucherAdapter to verify Ashadh accrual & 1 Shrawan reversal vouchers
        AccountRepository accountRepo = mock(AccountRepository.class);
        AccountGroupRepository groupRepo = mock(AccountGroupRepository.class);
        CompanyFinanceConfigRepository configRepo = mock(CompanyFinanceConfigRepository.class);
        JournalVoucherRepository voucherRepo = mock(JournalVoucherRepository.class);
        DocumentNumberService docNum = mock(DocumentNumberService.class);

        AccountGroup liabGrp = AccountGroup.create(tenantId, companyId, "2100", "Current Liabilities", "चालु दायित्व", AccountRootType.LIABILITY, null, 2);
        AccountGroup expGrp = AccountGroup.create(tenantId, companyId, "6000", "Expenses", "खर्च", AccountRootType.EXPENSE, null, 6);
        Account interestExp = Account.create(tenantId, companyId, expGrp, "6061", "Interest Expense", "ब्याज खर्च", AccountClassification.FINANCIAL_EXPENSE, false, false, "NPR", true);
        Account interestPayable = Account.create(tenantId, companyId, liabGrp, "2160", "Interest Payable", "तिर्नुपर्ने ब्याज", AccountClassification.OTHER_CURRENT_LIABILITY, false, false, "NPR", true);
        ReflectionTestUtils.setField(interestExp, "id", 6061L);
        ReflectionTestUtils.setField(interestPayable, "id", 2160L);

        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6061")).thenReturn(Optional.of(interestExp));
        when(accountRepo.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2160")).thenReturn(Optional.of(interestPayable));
        when(docNum.nextNumber(eq(tenantId), eq(companyId), any(), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("JV-208283-0001", "REV-208384-0001");

        AtomicLong vIdSeq = new AtomicLong(9500L);
        when(voucherRepo.save(any(JournalVoucher.class))).thenAnswer(inv -> {
            JournalVoucher v = inv.getArgument(0);
            ReflectionTestUtils.setField(v, "id", vIdSeq.incrementAndGet());
            return v;
        });

        FinanceLoanVoucherAdapter realAdapter = new FinanceLoanVoucherAdapter(
                accountRepo, groupRepo, configRepo, voucherRepo, fiscalYearRepository, docNum);
        service.setLoanVoucherPort(realAdapter);

        when(yearEndAccrualRepository.existsByTenantIdAndCompanyIdAndLoanIdAndFiscalYearId(tenantId, companyId, 503L, 82L))
                .thenReturn(false);
        when(yearEndAccrualRepository.save(any(LoanYearEndAccrual.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        service.bookYearEndInterest(tenantId, companyId, null, new BookYearEndInterestRequest(82L, List.of(503L)), "cfo");

        ArgumentCaptor<JournalVoucher> voucherCaptor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepo, org.mockito.Mockito.times(2)).save(voucherCaptor.capture());
        List<JournalVoucher> savedVouchers = voucherCaptor.getAllValues();

        JournalVoucher accrualVoucher = savedVouchers.get(0);
        assertThat(accrualVoucher.getVoucherDate()).isEqualTo(LocalDate.of(2026, 7, 15));
        assertThat(accrualVoucher.getFiscalYearId()).isEqualTo(82L);
        assertThat(accrualVoucher.getTotalDebit()).isEqualByComparingTo("3000.0000");
        assertThat(accrualVoucher.getTotalCredit()).isEqualByComparingTo("3000.0000");
        assertThat(accrualVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("6061") && l.getDebitAmount().compareTo(new BigDecimal("3000.00")) == 0);
        assertThat(accrualVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("2160") && l.getCreditAmount().compareTo(new BigDecimal("3000.00")) == 0);

        JournalVoucher reversalVoucher = savedVouchers.get(1);
        assertThat(reversalVoucher.getVoucherDate()).isEqualTo(LocalDate.of(2026, 7, 16));
        assertThat(reversalVoucher.getFiscalYearId()).isEqualTo(83L);
        assertThat(reversalVoucher.getTotalDebit()).isEqualByComparingTo("3000.0000");
        assertThat(reversalVoucher.getTotalCredit()).isEqualByComparingTo("3000.0000");
        assertThat(reversalVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("2160") && l.getDebitAmount().compareTo(new BigDecimal("3000.00")) == 0);
        assertThat(reversalVoucher.getLines()).anyMatch(l ->
                l.getAccount().getCode().equals("6061") && l.getCreditAmount().compareTo(new BigDecimal("3000.00")) == 0);

        ArgumentCaptor<LoanYearEndAccrual> accrualCaptor = ArgumentCaptor.forClass(LoanYearEndAccrual.class);
        verify(yearEndAccrualRepository).save(accrualCaptor.capture());
        assertThat(accrualCaptor.getValue().getAccrualVoucherId()).isEqualTo(9501L);
        assertThat(accrualCaptor.getValue().getReversalVoucherId()).isEqualTo(9502L);

        // Duplicate booking must fail with 409 Conflict
        when(yearEndAccrualRepository.existsByTenantIdAndCompanyIdAndLoanIdAndFiscalYearId(tenantId, companyId, 503L, 82L))
                .thenReturn(true);
        assertThatThrownBy(() -> service.bookYearEndInterest(
                tenantId, companyId, null, new BookYearEndInterestRequest(82L, List.of(503L)), "cfo"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already booked");
    }

    @Test
    @DisplayName("Phase 3 (3): book rejects with 409 Conflict when Ashadh end date <= booksLockDate")
    void bookYearEndInterestRejectsWhenLocked() {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "FY 2082/83", "2082/83", "2082-04-01", "2083-03-31",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 82L))
                .thenReturn(Optional.of(fy));

        Company company = Company.create(tenantId, "TEST", "Test Co");
        company.updateBooksLockDate(LocalDate.of(2026, 7, 15));
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> service.bookYearEndInterest(
                tenantId, companyId, null, new BookYearEndInterestRequest(82L, null), "cfo"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("books lock date");
    }

    @Test
    @DisplayName("Phase 3 (4): Short-term vs. long-term split puts OVERDRAFT 100% into short-term and splits TERM_EMI by 12 months")
    void loansSummaryReportSplitsShortTermAndLongTermAccurately() {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "FY 2082/83", "2082/83", "2082-04-01", "2083-03-31",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 82L))
                .thenReturn(Optional.of(fy));

        Loan odLoan = Loan.create(
                tenantId, companyId, 1L, 82L, "LN-OD-1",
                LenderType.BANK, "Nabil Bank", null,
                LoanType.OVERDRAFT, DisbursementMode.BANK_CASH, 2150L, null,
                new BigDecimal("250000.00"), new BigDecimal("250000.00"), new BigDecimal("500000.00"), BigDecimal.ZERO,
                new BigDecimal("8.00"), new BigDecimal("2.00"), new BigDecimal("10.00"),
                0, 0, LocalDate.of(2026, 1, 1), null,
                BigDecimal.ZERO, false, BigDecimal.ZERO, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(odLoan, "id", 601L);

        // 0% 24-month term loan of 240,000 => 10,000/month => 120,000 short-term, 120,000 long-term
        Loan termLoan = Loan.create(
                tenantId, companyId, 1L, 82L, "LN-TERM-1",
                LenderType.OWNER, "Founder", null,
                LoanType.TERM_EMI, DisbursementMode.BANK_CASH, 2310L, null,
                new BigDecimal("240000.00"), new BigDecimal("240000.00"), null, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                24, 0, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 8, 1),
                new BigDecimal("10000.00"), true, new BigDecimal("15.00"), "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(termLoan, "id", 602L);

        when(loanRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, 1L))
                .thenReturn(List.of(odLoan, termLoan));
        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateAscIdAsc(eq(tenantId), eq(companyId), anyLong()))
                .thenReturn(List.of());

        LoansSummaryReportResponse report = service.getLoansSummaryReport(tenantId, companyId, null, 82L);

        assertThat(report.totalClosingBalance()).isEqualByComparingTo("490000.00");
        assertThat(report.totalShortTerm()).isEqualByComparingTo("370000.00"); // 250k OD + 120k (12 mos)
        assertThat(report.totalLongTerm()).isEqualByComparingTo("120000.00");  // 120k (>12 mos)

        byte[] xlsxBytes = new LoanExportService().exportLoansSummaryExcel(report);
        assertThat(xlsxBytes.length).isGreaterThan(100);
        assertThat(xlsxBytes[0]).isEqualTo((byte) 'P');
        assertThat(xlsxBytes[1]).isEqualTo((byte) 'K');
    }

    @Test
    @DisplayName("Phase 3 (5): Statement running balance starts at opening balance and ends at outstandingPrincipal")
    void statementRunningBalanceReconcilesToOutstandingPrincipal() {
        Loan loan = sampleTermLoan(701L, LenderType.PERSON, true, new BigDecimal("15.00"), new BigDecimal("950000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 701L))
                .thenReturn(Optional.of(loan));

        LoanPayment p1 = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 701L, "LP-1", LoanPaymentType.INSTALMENT,
                LocalDate.of(2026, 3, 1), new BigDecimal("30000.00"), new BigDecimal("9583.33"),
                BigDecimal.ZERO, new BigDecimal("1437.50"), new BigDecimal("38145.83"),
                1020L, null, 9101L, "admin"
        );
        LoanPayment p2Cancelled = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 701L, "LP-2", LoanPaymentType.EXTRA_REPAYMENT,
                LocalDate.of(2026, 3, 10), new BigDecimal("50000.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("50000.00"),
                1020L, null, 9102L, "admin"
        );
        p2Cancelled.cancel();
        LoanPayment p3 = LoanPayment.create(
                tenantId, companyId, 1L, 1L, 701L, "LP-3", LoanPaymentType.EXTRA_REPAYMENT,
                LocalDate.of(2026, 4, 1), new BigDecimal("20000.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20000.00"),
                1020L, null, 9103L, "admin"
        );

        when(paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateAscIdAsc(tenantId, companyId, 701L))
                .thenReturn(List.of(p1, p2Cancelled, p3));

        LoanStatementResponse statement = service.getLoanStatement(tenantId, companyId, 701L, null);

        assertThat(statement.openingBalance()).isEqualByComparingTo("0.00");
        assertThat(statement.totalReceived()).isEqualByComparingTo("1000000.00");
        assertThat(statement.totalPrincipalRepaid()).isEqualByComparingTo("50000.00");
        assertThat(statement.totalInterest()).isEqualByComparingTo("9583.33");
        assertThat(statement.totalTds()).isEqualByComparingTo("1437.50");
        assertThat(statement.closingBalance()).isEqualByComparingTo(loan.getOutstandingPrincipal());
        assertThat(statement.lines().get(statement.lines().size() - 1).runningBalance())
                .isEqualByComparingTo(loan.getOutstandingPrincipal());

        byte[] xlsxBytes = new LoanExportService().exportLoanStatementExcel(statement);
        assertThat(xlsxBytes.length).isGreaterThan(100);
        assertThat(xlsxBytes[0]).isEqualTo((byte) 'P');
        assertThat(xlsxBytes[1]).isEqualTo((byte) 'K');
    }

    @Test
    @DisplayName("Edit Loan (1): Metadata edits (lenderName, lenderPan, notes) succeed even after POSTED payment exists")
    void editLoanMetadataSucceedsAfterPostedPayment() {
        Loan loan = sampleTermLoan(801L, LenderType.PERSON, true, new BigDecimal("15.00"), new BigDecimal("950000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 801L))
                .thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.existsByTenantIdAndCompanyIdAndLoanIdAndStatus(
                tenantId, companyId, 801L, LoanPaymentStatus.POSTED)).thenReturn(true);

        UpdateLoanRequest request = new UpdateLoanRequest(
                "Updated Lender Pvt. Ltd.",
                "601234567",
                "Corrected PAN and agreement reference",
                null,
                loan.getFirstDueDate(),
                loan.getTenureMonths(),
                true,
                new BigDecimal("15.00")
        );

        LoanResponse updated = service.updateLoan(tenantId, companyId, 801L, request, "admin");

        assertThat(updated.lenderName()).isEqualTo("Updated Lender Pvt. Ltd.");
        assertThat(updated.lenderPan()).isEqualTo("601234567");
        assertThat(updated.notes()).isEqualTo("Corrected PAN and agreement reference");
        assertThat(updated.emiAmount()).isEqualByComparingTo("21992.61");
    }

    @Test
    @DisplayName("Edit Loan (2): Editing tenureMonths and withholdTdsOnInterest succeeds before payment and recalculates EMI")
    void editLoanFinancialTermsSucceedsBeforePaymentAndRecalculatesEmi() {
        Loan loan = sampleTermLoan(802L, LenderType.BANK, false, BigDecimal.ZERO, new BigDecimal("1000000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 802L))
                .thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.existsByTenantIdAndCompanyIdAndLoanIdAndStatus(
                tenantId, companyId, 802L, LoanPaymentStatus.POSTED)).thenReturn(false);
        when(yearEndAccrualRepository.existsByTenantIdAndCompanyIdAndLoanId(tenantId, companyId, 802L))
                .thenReturn(false);

        LocalDate newFirstDue = LocalDate.of(2026, 4, 1);
        UpdateLoanRequest request = new UpdateLoanRequest(
                "Nabil Bank Corporate",
                "300012345",
                "Shortened to 36 months",
                null,
                newFirstDue,
                36,
                true,
                new BigDecimal("15.00")
        );

        LoanResponse updated = service.updateLoan(tenantId, companyId, 802L, request, "admin");

        assertThat(updated.tenureMonths()).isEqualTo(36);
        assertThat(updated.firstDueDate()).isEqualTo(newFirstDue);
        assertThat(updated.withholdTdsOnInterest()).isTrue();
        assertThat(updated.tdsRate()).isEqualByComparingTo("15.00");
        assertThat(updated.emiAmount()).isNotEqualByComparingTo("21992.61");
        assertThat(updated.emiAmount()).isGreaterThan(new BigDecimal("30000.00"));
    }

    @Test
    @DisplayName("Edit Loan (3): Editing tenureMonths or withholdTdsOnInterest fails with 409 Conflict after POSTED payment")
    void editLoanFinancialTermsFailsWithConflictAfterPostedPayment() {
        Loan loan = sampleTermLoan(803L, LenderType.BANK, false, BigDecimal.ZERO, new BigDecimal("950000.00"));
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 803L))
                .thenReturn(Optional.of(loan));
        when(paymentRepository.existsByTenantIdAndCompanyIdAndLoanIdAndStatus(
                tenantId, companyId, 803L, LoanPaymentStatus.POSTED)).thenReturn(true);

        UpdateLoanRequest request = new UpdateLoanRequest(
                "Test Lender",
                null,
                null,
                null,
                loan.getFirstDueDate(),
                48,
                true,
                new BigDecimal("15.00")
        );

        assertThatThrownBy(() -> service.updateLoan(tenantId, companyId, 803L, request, "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Cancel posted payments first or use Change Rate");
    }

    @Test
    @DisplayName("Edit Loan (4): Editing a CLOSED loan fails with 409 Conflict")
    void editClosedLoanFailsWithConflict() {
        Loan loan = sampleTermLoan(804L, LenderType.BANK, false, BigDecimal.ZERO, BigDecimal.ZERO);
        loan.close();
        when(loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 804L))
                .thenReturn(Optional.of(loan));

        UpdateLoanRequest request = new UpdateLoanRequest(
                "Edited Name", null, "Note", null, null, null, null, null
        );

        assertThatThrownBy(() -> service.updateLoan(tenantId, companyId, 804L, request, "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("closed");
    }

    private Loan sampleTermLoan(Long id, LenderType lenderType, boolean withholdTds,
                                BigDecimal tdsRate, BigDecimal outstanding) {
        Loan loan = Loan.create(
                tenantId, companyId, 1L, 1L, "LN-" + id,
                lenderType, "Test Lender", null,
                LoanType.TERM_EMI, DisbursementMode.BANK_CASH, 2310L, null,
                new BigDecimal("1000000.00"), outstanding, null, BigDecimal.ZERO,
                new BigDecimal("8.50"), new BigDecimal("3.00"), new BigDecimal("11.50"),
                60, 0, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1),
                new BigDecimal("21992.61"), withholdTds, tdsRate, "NPR", null, "admin"
        );
        ReflectionTestUtils.setField(loan, "id", id);
        return loan;
    }

    private CreateLoanRequest baseRequest(LenderType lenderType, DisbursementMode mode, LocalDate disbursementDate) {
        return new CreateLoanRequest(
                1L, null, null, lenderType, "Test Lender", null,
                LoanType.TERM_EMI, mode, null, null, null,
                new BigDecimal("1000000.00"), null, null, BigDecimal.ZERO,
                new BigDecimal("8.50"), new BigDecimal("3.00"), null,
                60, 0, disbursementDate, disbursementDate.plusMonths(1),
                null, null, null, "NPR", null
        );
    }
}
