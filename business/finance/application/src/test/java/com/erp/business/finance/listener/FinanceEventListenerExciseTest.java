package com.erp.business.finance.listener;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceEventListenerExciseTest {

    @Mock private CompanyFinanceConfigRepository configRepository;
    @Mock private JournalVoucherRepository voucherRepository;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private ChartOfAccountsService coaService;
    @Mock private AccountRepository accountRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private CompanyRepository companyRepository;

    @InjectMocks
    private FinanceEventListener listener;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    private CompanyFinanceConfig config;
    private Account vatInputAccount;
    private Account vatOutputAccount;
    private Account excisePayableAccount;
    private Account exciseReceivableAccount;

    @BeforeEach
    void setUp() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        AccountGroup revGroup = AccountGroup.create(tenantId, companyId, "4000", "Revenue", "आम्दानी", AccountRootType.REVENUE, null, 4);
        AccountGroup cogsGroup = AccountGroup.create(tenantId, companyId, "5000", "COGS", "लागत", AccountRootType.EXPENSE, null, 5);

        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", true);
        Account ar = Account.create(tenantId, companyId, assetGroup, "1030", "Accounts Receivable", "उधारो", false, true, "NPR", true);
        Account inventory = Account.create(tenantId, companyId, assetGroup, "1040", "Inventory", "मौज्दात", false, false, "NPR", true);
        Account ap = Account.create(tenantId, companyId, liabGroup, "2010", "Accounts Payable", "साहु", false, true, "NPR", true);
        vatOutputAccount = Account.create(tenantId, companyId, liabGroup, "2030", "VAT Output 13%", "बिक्री भ्याट", AccountClassification.OUTPUT_VAT, false, false, "NPR", true);
        vatInputAccount = Account.create(tenantId, companyId, liabGroup, "2040", "VAT Input 13%", "खरिद भ्याट", AccountClassification.INPUT_VAT, false, false, "NPR", true);
        excisePayableAccount = Account.create(tenantId, companyId, liabGroup, "2060", "Excise Duty Payable", "अन्तःशुल्क तिर्नुपर्ने", AccountClassification.DUTIES_AND_TAXES, false, false, "NPR", true);
        exciseReceivableAccount = Account.create(tenantId, companyId, assetGroup, "1055", "Excise Duty Receivable", "दाबी गर्न मिल्ने अन्तःशुल्क", AccountClassification.OTHER_CURRENT_ASSET, false, false, "NPR", true);
        Account sales = Account.create(tenantId, companyId, revGroup, "4010", "Sales Revenue", "बिक्री", false, false, "NPR", true);
        Account cogs = Account.create(tenantId, companyId, cogsGroup, "5010", "COGS", "लागत", false, false, "NPR", true);
        Account qr = Account.create(tenantId, companyId, assetGroup, "1021", "QR", "क्युआर", true, true, "NPR", true);
        Account card = Account.create(tenantId, companyId, assetGroup, "1022", "Card", "कार्ड", true, true, "NPR", true);

        ReflectionTestUtils.setField(cash, "id", 101L);
        ReflectionTestUtils.setField(ar, "id", 103L);
        ReflectionTestUtils.setField(inventory, "id", 104L);
        ReflectionTestUtils.setField(ap, "id", 201L);
        ReflectionTestUtils.setField(vatOutputAccount, "id", 203L);
        ReflectionTestUtils.setField(vatInputAccount, "id", 204L);
        ReflectionTestUtils.setField(excisePayableAccount, "id", 206L);
        ReflectionTestUtils.setField(exciseReceivableAccount, "id", 155L);
        ReflectionTestUtils.setField(sales, "id", 401L);
        ReflectionTestUtils.setField(cogs, "id", 501L);
        ReflectionTestUtils.setField(qr, "id", 121L);
        ReflectionTestUtils.setField(card, "id", 122L);

        config = CompanyFinanceConfig.createDefault(tenantId, companyId);
        config.updateAccounts(cash, null, ar, ap, sales, cogs, inventory, vatOutputAccount, vatInputAccount, null, null, qr, card);
        listener.setCompanyRepository(companyRepository);
    }

    @Test
    @DisplayName("Sales invoice with output excise credits Excise Duty Payable (2060) without touching 2040 INPUT_VAT")
    void onSalesInvoiceIssuedPostsExcisePayableSeparately() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("SV-2083-0001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2060"))
                .thenReturn(Optional.of(excisePayableAccount));

        SalesInvoiceIssuedEvent event = new SalesInvoiceIssuedEvent(
                tenantId, companyId, null, null, 50L, "SL-2083-0001", 200L, "Buyer Co", "123456789",
                LocalDate.of(2026, 8, 15),
                new BigDecimal("9500.00"), BigDecimal.ZERO, new BigDecimal("10500.00"), BigDecimal.ZERO,
                new BigDecimal("1365.00"), new BigDecimal("11865.00"),
                "TAX_INVOICE", Instant.now(), "admin", List.of(), new BigDecimal("1000.00"));

        listener.onSalesInvoiceIssued(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(saved.getTotalDebit()).isEqualByComparingTo("11865.0000");
        assertThat(saved.getTotalCredit()).isEqualByComparingTo("11865.0000");

        assertThat(saved.getLines().stream().anyMatch(l -> "2040".equals(l.getAccount().getCode()))).isFalse();
        JournalVoucherLine exciseLine = saved.getLines().stream()
                .filter(l -> "2060".equals(l.getAccount().getCode()))
                .findFirst().orElseThrow();
        assertThat(exciseLine.getCreditAmount()).isEqualByComparingTo("1000.0000");
    }

    @Test
    @DisplayName("Purchase invoice debits 1055 Excise Receivable for claim_back=true and capitalizes claim_back=false into Inventory")
    void onPurchaseInvoicePostedSplitsClaimableAndCapitalizedExcise() {
        Company vatCompany = mock(Company.class);
        when(vatCompany.isVatRegistered()).thenReturn(true);
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(vatCompany));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("PIV-2083-0001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1055"))
                .thenReturn(Optional.of(exciseReceivableAccount));

        PurchaseInvoicePostedEvent event = new PurchaseInvoicePostedEvent(
                tenantId, companyId, null, null, 60L, "PB-EXC-01",
                LocalDate.of(2026, 8, 15), 300L, "SUP-1", "Spirit Co", "601234567",
                new BigDecimal("2000.00"), new BigDecimal("2000.00"), BigDecimal.ZERO,
                new BigDecimal("279.50"), BigDecimal.ZERO, new BigDecimal("2429.50"), new BigDecimal("2429.50"),
                "DIRECT", Instant.now(), "admin", List.of(),
                new BigDecimal("100.00"), new BigDecimal("50.00"));

        listener.onPurchaseInvoicePosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(saved.getTotalDebit()).isEqualByComparingTo("2429.5000");
        assertThat(saved.getTotalCredit()).isEqualByComparingTo("2429.5000");

        JournalVoucherLine invLine = saved.getLines().stream()
                .filter(l -> "1040".equals(l.getAccount().getCode()))
                .findFirst().orElseThrow();
        assertThat(invLine.getDebitAmount()).isEqualByComparingTo("2050.0000");

        JournalVoucherLine claimLine = saved.getLines().stream()
                .filter(l -> "1055".equals(l.getAccount().getCode()))
                .findFirst().orElseThrow();
        assertThat(claimLine.getDebitAmount()).isEqualByComparingTo("100.0000");
    }
}
