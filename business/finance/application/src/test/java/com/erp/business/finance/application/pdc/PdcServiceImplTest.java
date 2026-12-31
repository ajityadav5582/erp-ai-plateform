package com.erp.business.finance.application.pdc;

import com.erp.business.finance.application.pdc.PdcDtos.BouncePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CancelPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.ClearPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CreatePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.DepositPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.PdcChequeResponse;
import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.pdc.PdcCheque;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcPartyType;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.domain.pdc.PdcStatus;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;
import com.erp.platform.shared.event.PdcStatusSyncEvent;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PdcServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 3L;
    private static final Long BRANCH_ID = 10L;
    private static final Long FY_ID = 3L;

    @Mock
    private PdcChequeRepository pdcRepository;
    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountGroupRepository accountGroupRepository;
    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private DocumentNumberService documentNumberService;
    @Mock
    private ChartOfAccountsService coaService;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PdcServiceImpl service;

    private Account bankAccount;
    private Account arAccount;
    private Account apAccount;
    private Account pdcReceivableAccount;
    private Account pdcPayableAccount;
    private Account expenseAccount;
    private CompanyFinanceConfig config;

    private final List<JournalVoucher> savedVouchers = new ArrayList<>();
    private final AtomicLong idSeq = new AtomicLong(100);

    @BeforeEach
    void setUp() {
        savedVouchers.clear();
        service = new PdcServiceImpl(
                pdcRepository, configRepository, accountRepository, accountGroupRepository,
                voucherRepository, documentNumberService, coaService, fiscalYearRepository, eventPublisher
        );

        AccountGroup assetGroup = AccountGroup.create(TENANT_ID, COMPANY_ID, "1100", "Current Assets", null, AccountRootType.ASSET, null, 1);
        AccountGroup liabGroup = AccountGroup.create(TENANT_ID, COMPANY_ID, "2100", "Current Liabilities", null, AccountRootType.LIABILITY, null, 2);
        AccountGroup expGroup = AccountGroup.create(TENANT_ID, COMPANY_ID, "6000", "Operating Expenses", null, AccountRootType.EXPENSE, null, 6);

        bankAccount = Account.create(TENANT_ID, COMPANY_ID, assetGroup, "1020", "Nabil Bank", null, AccountClassification.BANK, true, true, "NPR", true);
        ReflectionTestUtils.setField(bankAccount, "id", 1020L);

        pdcReceivableAccount = Account.create(TENANT_ID, COMPANY_ID, assetGroup, "1025", "Cheques in Hand / PDC Receivable", null, AccountClassification.OTHER_CURRENT_ASSET, false, true, "NPR", true);
        ReflectionTestUtils.setField(pdcReceivableAccount, "id", 1025L);

        arAccount = Account.create(TENANT_ID, COMPANY_ID, assetGroup, "1030", "Accounts Receivable", null, AccountClassification.ACCOUNTS_RECEIVABLE, false, true, "NPR", true);
        ReflectionTestUtils.setField(arAccount, "id", 1030L);

        apAccount = Account.create(TENANT_ID, COMPANY_ID, liabGroup, "2010", "Accounts Payable", null, AccountClassification.ACCOUNTS_PAYABLE, false, true, "NPR", true);
        ReflectionTestUtils.setField(apAccount, "id", 2010L);

        pdcPayableAccount = Account.create(TENANT_ID, COMPANY_ID, liabGroup, "2015", "PDC Payable", null, AccountClassification.OTHER_CURRENT_LIABILITY, false, true, "NPR", true);
        ReflectionTestUtils.setField(pdcPayableAccount, "id", 2015L);

        expenseAccount = Account.create(TENANT_ID, COMPANY_ID, expGroup, "6090", "Bank Charges", null, AccountClassification.OPERATING_EXPENSE, false, false, "NPR", false);
        ReflectionTestUtils.setField(expenseAccount, "id", 6090L);

        config = CompanyFinanceConfig.createDefault(TENANT_ID, COMPANY_ID);
        config.updateAccounts(null, bankAccount, arAccount, apAccount, null, null, null, null, null, null);
        config.setDefaultPdcReceivableAccount(pdcReceivableAccount);
        config.setDefaultPdcPayableAccount(pdcPayableAccount);

        lenient().when(configRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_ID)).thenReturn(Optional.of(config));
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 1020L)).thenReturn(Optional.of(bankAccount));
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 1025L)).thenReturn(Optional.of(pdcReceivableAccount));
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 2015L)).thenReturn(Optional.of(pdcPayableAccount));
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndCode(TENANT_ID, COMPANY_ID, "6090")).thenReturn(Optional.of(expenseAccount));

        CompanyFiscalYear fy = org.mockito.Mockito.mock(CompanyFiscalYear.class);
        lenient().when(fy.getId()).thenReturn(FY_ID);
        lenient().when(fy.getCode()).thenReturn("2083/84");
        lenient().when(fy.getStartDateAd()).thenReturn(LocalDate.of(2026, 7, 17));
        lenient().when(fy.getEndDateAd()).thenReturn(LocalDate.of(2027, 7, 16));
        lenient().when(fy.isActive()).thenReturn(true);
        lenient().when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(fy));
        lenient().when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID)).thenReturn(Optional.of(fy));

        lenient().when(documentNumberService.nextNumber(anyLong(), anyLong(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> inv.getArgument(4, String.class) + "0001");

        lenient().when(voucherRepository.save(any(JournalVoucher.class))).thenAnswer(inv -> {
            JournalVoucher v = inv.getArgument(0);
            if (v.getId() == null) {
                ReflectionTestUtils.setField(v, "id", idSeq.incrementAndGet());
            }
            savedVouchers.add(v);
            return v;
        });

        lenient().when(pdcRepository.save(any(PdcCheque.class))).thenAnswer(inv -> {
            PdcCheque p = inv.getArgument(0);
            if (p.getId() == null) {
                ReflectionTestUtils.setField(p, "id", idSeq.incrementAndGet());
            }
            return p;
        });
    }

    @Test
    void receivedPdc_pendingDepositedCleared_postsHoldingAndClearingJvsWithBankReference_andIsIdempotent() {
        PdcChequeResponse created = service.createStandalone(TENANT_ID, COMPANY_ID, new CreatePdcRequest(
                PdcDirection.RECEIVED, "NBL-9001", LocalDate.of(2026, 8, 15),
                "Nabil Bank", "Kantipath", PdcPartyType.CUSTOMER, 42L, "Everest Traders",
                null, new BigDecimal("50000.00"), BRANCH_ID, LocalDate.of(2026, 8, 1), "30-day PDC"
        ), "admin");

        assertThat(created.status()).isEqualTo(PdcStatus.PENDING);
        assertThat(created.direction()).isEqualTo(PdcDirection.RECEIVED);
        assertThat(created.pdcVoucherId()).isNotNull();

        // Holding JV: Dr PDC Receivable (1025) / Cr AR (1030)
        JournalVoucher holdingJv = savedVouchers.get(0);
        assertThat(holdingJv.getTotalDebit()).isEqualByComparingTo("50000.0000");
        assertThat(holdingJv.getTotalCredit()).isEqualByComparingTo("50000.0000");
        assertThat(holdingJv.getLines().get(0).getAccount().getCode()).isEqualTo("1025");
        assertThat(holdingJv.getLines().get(0).getDebitAmount()).isEqualByComparingTo("50000.0000");
        assertThat(holdingJv.getLines().get(1).getAccount().getCode()).isEqualTo("1030");
        assertThat(holdingJv.getLines().get(1).getCreditAmount()).isEqualByComparingTo("50000.0000");

        PdcCheque entity = PdcCheque.create(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID,
                PdcDirection.RECEIVED, PdcSourceType.CUSTOMER_RECEIPT, 77L,
                "NBL-9001", LocalDate.of(2026, 8, 15),
                "Nabil Bank", "Kantipath", PdcPartyType.CUSTOMER, 42L, "Everest Traders",
                null, new BigDecimal("50000.00"), null, "admin"
        );
        ReflectionTestUtils.setField(entity, "id", 555L);
        when(pdcRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 555L)).thenReturn(Optional.of(entity));

        // Step 1: Deposit
        PdcChequeResponse deposited = service.depositPdc(TENANT_ID, COMPANY_ID, 555L,
                new DepositPdcRequest(1020L, LocalDate.of(2026, 8, 15), "Deposited at counter"), "admin");
        assertThat(deposited.status()).isEqualTo(PdcStatus.DEPOSITED);
        assertThat(deposited.depositAccountId()).isEqualTo(1020L);

        // Step 2: Clear -> Dr Bank (1020) w/ bank_reference / Cr PDC Receivable (1025)
        PdcChequeResponse cleared = service.clearPdc(TENANT_ID, COMPANY_ID, 555L,
                new ClearPdcRequest(1020L, LocalDate.of(2026, 8, 16), "Cleared"), "admin");
        assertThat(cleared.status()).isEqualTo(PdcStatus.CLEARED);
        assertThat(cleared.clearingVoucherId()).isNotNull();

        JournalVoucher clearJv = savedVouchers.get(savedVouchers.size() - 1);
        assertThat(clearJv.getTotalDebit()).isEqualByComparingTo("50000.0000");
        assertThat(clearJv.getTotalCredit()).isEqualByComparingTo("50000.0000");
        JournalVoucherLine bankLine = clearJv.getLines().get(0);
        assertThat(bankLine.getAccount().getCode()).isEqualTo("1020");
        assertThat(bankLine.getDebitAmount()).isEqualByComparingTo("50000.0000");
        assertThat(bankLine.getBankReference()).isEqualTo("NBL-9001");
        assertThat(clearJv.getLines().get(1).getAccount().getCode()).isEqualTo("1025");

        ArgumentCaptor<Object> syncCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(syncCaptor.capture());
        assertThat(syncCaptor.getAllValues().stream().filter(PdcStatusSyncEvent.class::isInstance)).hasSize(2);

        // Idempotency guard: double-clear or bounce after clear rejects with ConflictException
        assertThatThrownBy(() -> service.clearPdc(TENANT_ID, COMPANY_ID, 555L,
                new ClearPdcRequest(1020L, LocalDate.of(2026, 8, 17), null), "admin"))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.bouncePdc(TENANT_ID, COMPANY_ID, 555L,
                new BouncePdcRequest("Late bounce", BigDecimal.ZERO, LocalDate.of(2026, 8, 17)), "admin"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void receivedPdc_bounceWithCharges_reversesArAndRecordsCharge() {
        PdcCheque entity = PdcCheque.create(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID,
                PdcDirection.RECEIVED, PdcSourceType.STANDALONE, null,
                "NIC-3030", LocalDate.of(2026, 8, 15),
                "NIC Asia", null, PdcPartyType.CUSTOMER, 42L, "Everest Traders",
                1020L, new BigDecimal("25000.00"), null, "admin"
        );
        ReflectionTestUtils.setField(entity, "id", 556L);
        when(pdcRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 556L)).thenReturn(Optional.of(entity));

        PdcChequeResponse bounced = service.bouncePdc(TENANT_ID, COMPANY_ID, 556L,
                new BouncePdcRequest("Insufficient funds", new BigDecimal("500.00"), LocalDate.of(2026, 8, 16)),
                "admin");

        assertThat(bounced.status()).isEqualTo(PdcStatus.BOUNCED);
        assertThat(bounced.bounceCharges()).isEqualByComparingTo("500.00");
        assertThat(bounced.bounceVoucherId()).isNotNull();

        JournalVoucher bounceJv = savedVouchers.get(savedVouchers.size() - 1);
        assertThat(bounceJv.getTotalDebit()).isEqualByComparingTo("25500.0000");
        assertThat(bounceJv.getTotalCredit()).isEqualByComparingTo("25500.0000");
        assertThat(bounceJv.getLines().get(0).getAccount().getCode()).isEqualTo("1030"); // Dr AR
        assertThat(bounceJv.getLines().get(1).getAccount().getCode()).isEqualTo("1025"); // Cr PDC Receivable
        assertThat(bounceJv.getLines().get(3).getBankReference()).isEqualTo("NIC-3030");
    }

    @Test
    void issuedPdc_clearAndCancel_maintainExactDrCrBalance() {
        // Record via operational event (SupplierPayment)
        service.recordFromOperationalEvent(new PdcChequeRecordedEvent(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID,
                "ISSUED", "SUPPLIER_PAYMENT", 88L, "PAY-00088",
                "SUPPLIER", 99L, "Himalayan Suppliers",
                "GIME-441", LocalDate.of(2026, 9, 1),
                "Global IME Bank", "1020", new BigDecimal("40000.00"), BigDecimal.ZERO,
                LocalDate.of(2026, 8, 10), "admin"
        ));

        JournalVoucher holdingJv = savedVouchers.get(0);
        assertThat(holdingJv.getTotalDebit()).isEqualByComparingTo("40000.0000");
        assertThat(holdingJv.getTotalCredit()).isEqualByComparingTo("40000.0000");
        assertThat(holdingJv.getLines().get(0).getAccount().getCode()).isEqualTo("2010"); // Dr AP
        assertThat(holdingJv.getLines().get(1).getAccount().getCode()).isEqualTo("2015"); // Cr PDC Payable

        // Test clear on source event
        PdcCheque issuedPdc = PdcCheque.create(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID,
                PdcDirection.ISSUED, PdcSourceType.SUPPLIER_PAYMENT, 88L,
                "GIME-441", LocalDate.of(2026, 9, 1),
                "Global IME Bank", null, PdcPartyType.SUPPLIER, 99L, "Himalayan Suppliers",
                1020L, new BigDecimal("40000.00"), null, "admin"
        );
        ReflectionTestUtils.setField(issuedPdc, "id", 557L);
        when(pdcRepository.findBySourceForUpdate(TENANT_ID, COMPANY_ID, PdcSourceType.SUPPLIER_PAYMENT, 88L))
                .thenReturn(Optional.of(issuedPdc));

        boolean handled = service.clearFromSourceEventIfPresent(
                TENANT_ID, COMPANY_ID, PdcSourceType.SUPPLIER_PAYMENT, 88L,
                LocalDate.of(2026, 9, 1), "1020", "admin");
        assertThat(handled).isTrue();
        assertThat(issuedPdc.getStatus()).isEqualTo(PdcStatus.CLEARED);

        JournalVoucher clearJv = savedVouchers.get(savedVouchers.size() - 1);
        assertThat(clearJv.getLines().get(0).getAccount().getCode()).isEqualTo("2015"); // Dr PDC Payable
        assertThat(clearJv.getLines().get(1).getAccount().getCode()).isEqualTo("1020"); // Cr Bank
        assertThat(clearJv.getLines().get(1).getBankReference()).isEqualTo("GIME-441");

        // Test cancel reversal on standalone ISSUED PDC
        PdcCheque cancelPdc = PdcCheque.create(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID,
                PdcDirection.ISSUED, PdcSourceType.SUPPLIER_PAYMENT, 89L,
                "GIME-442", LocalDate.of(2026, 9, 5),
                "Global IME Bank", null, PdcPartyType.SUPPLIER, 99L, "Himalayan Suppliers",
                1020L, new BigDecimal("15000.00"), null, "admin"
        );
        ReflectionTestUtils.setField(cancelPdc, "id", 558L);
        when(pdcRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 558L)).thenReturn(Optional.of(cancelPdc));

        PdcChequeResponse cancelled = service.cancelPdc(TENANT_ID, COMPANY_ID, 558L,
                new CancelPdcRequest("Replaced by RTGS", LocalDate.of(2026, 8, 25)), "admin");
        assertThat(cancelled.status()).isEqualTo(PdcStatus.CANCELLED);

        JournalVoucher cancelJv = savedVouchers.get(savedVouchers.size() - 1);
        assertThat(cancelJv.getLines().get(0).getAccount().getCode()).isEqualTo("2015"); // Dr PDC Payable
        assertThat(cancelJv.getLines().get(1).getAccount().getCode()).isEqualTo("2010"); // Cr AP
        assertThat(cancelJv.getTotalDebit()).isEqualByComparingTo("15000.0000");
        assertThat(cancelJv.getTotalCredit()).isEqualByComparingTo("15000.0000");
    }
}
