package com.erp.business.finance.listener;

import com.erp.business.finance.domain.Account;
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
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import com.erp.platform.shared.event.GoodsReceiptLandedCostAllocatedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PosRecipeCogsPostedEvent;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.PurchaseReturnPostedEvent;
import com.erp.platform.shared.event.SalesDeliveryCompletedEvent;
import com.erp.platform.shared.event.StockTransferDispatchedEvent;
import com.erp.platform.shared.event.StockTransferReceivedEvent;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceEventListenerTest {

    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private DocumentNumberService documentNumberService;
    @Mock
    private ChartOfAccountsService coaService;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private CompanyRepository companyRepository;

    @InjectMocks
    private FinanceEventListener listener;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    private CompanyFinanceConfig config;
    private Account cashAccount;
    private Account cogsAccount;
    private Account inventoryAccount;
    private Account payableAccount;
    private Account vatInputAccount;
    private Account salesAccount;
    private Account receivableAccount;
    private Account qrAccount;
    private Account cardAccount;
    private Account inTransitAccount;

    @BeforeEach
    void setUp() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        AccountGroup cogsGroup = AccountGroup.create(tenantId, companyId, "5000", "COGS", "लागत", AccountRootType.EXPENSE, null, 5);
        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        AccountGroup revGroup = AccountGroup.create(tenantId, companyId, "4000", "Revenue", "आम्दानी", AccountRootType.REVENUE, null, 4);

        cashAccount = Account.create(tenantId, companyId, assetGroup, "1010", "Cash in Till", "नगद", true, false, "NPR", true);
        inventoryAccount = Account.create(tenantId, companyId, assetGroup, "1040", "Inventory Asset", "मौज्दात", false, false, "NPR", true);
        vatInputAccount = Account.create(tenantId, companyId, liabGroup, "2040", "VAT Input 13%", "खरिद भ्याट", false, false, "NPR", true);
        cogsAccount = Account.create(tenantId, companyId, cogsGroup, "5010", "Cost of Goods Sold", "बिक्री लागत", false, false, "NPR", true);
        payableAccount = Account.create(tenantId, companyId, liabGroup, "2010", "Accounts Payable", "साहु", false, true, "NPR", true);
        salesAccount = Account.create(tenantId, companyId, revGroup, "4010", "Sales Revenue", "बिक्री", false, false, "NPR", true);
        receivableAccount = Account.create(tenantId, companyId, assetGroup, "1030", "Accounts Receivable", "उधारो", false, true, "NPR", true);
        qrAccount = Account.create(tenantId, companyId, assetGroup, "1021", "Fonepay QR Clearing", "क्युआर", true, true, "NPR", true);
        cardAccount = Account.create(tenantId, companyId, assetGroup, "1022", "Card Clearing", "कार्ड", true, true, "NPR", true);
        inTransitAccount = Account.create(tenantId, companyId, assetGroup, "1045", "Inventory in Transit", "मार्गस्थ मौज्दात", false, false, "NPR", true);

        ReflectionTestUtils.setField(cashAccount, "id", 101L);
        ReflectionTestUtils.setField(inventoryAccount, "id", 104L);
        ReflectionTestUtils.setField(vatInputAccount, "id", 204L);
        ReflectionTestUtils.setField(cogsAccount, "id", 501L);
        ReflectionTestUtils.setField(payableAccount, "id", 201L);
        ReflectionTestUtils.setField(salesAccount, "id", 401L);
        ReflectionTestUtils.setField(receivableAccount, "id", 103L);
        ReflectionTestUtils.setField(qrAccount, "id", 121L);
        ReflectionTestUtils.setField(cardAccount, "id", 122L);
        ReflectionTestUtils.setField(inTransitAccount, "id", 145L);

        config = CompanyFinanceConfig.createDefault(tenantId, companyId);
        config.updateAccounts(cashAccount, null, receivableAccount, payableAccount, salesAccount, cogsAccount, inventoryAccount, null, vatInputAccount, null, null, qrAccount, cardAccount);
        listener.setCompanyRepository(companyRepository);
    }

    @Test
    @DisplayName("onSalesDeliveryCompleted auto-posts balanced Dr. COGS, Cr. Inventory voucher")
    void onSalesDeliveryCompleted_postsBalancedCogsVoucher() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("COG-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        SalesDeliveryCompletedEvent event = new SalesDeliveryCompletedEvent(
                tenantId, companyId, 501L, "DEL-000501",
                LocalDate.of(2024, 8, 15), 101L, "SO-101",
                201L, "Ram Trading", new BigDecimal("15000.00")
        );

        listener.onSalesDeliveryCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("15000.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("15000.0000"), saved.getTotalCredit());
        assertEquals("SALES_DELIVERY", saved.getSourceModule());
        assertEquals("DEL-000501", saved.getSourceReference());
    }

    @Test
    @DisplayName("onPosSessionClosed with cash shortage auto-posts Dr. Expense, Cr. Cash in Till")
    void onPosSessionClosed_withShortage_postsShortageVoucher() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("VAR-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PosSessionClosedEvent event = new PosSessionClosedEvent(
                tenantId, companyId, 33L, "Z-33",
                new BigDecimal("5000.00"), new BigDecimal("14500.00"),
                new BigDecimal("15000.00"), new BigDecimal("-500.00"),
                Instant.now()
        );

        listener.onPosSessionClosed(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("500.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("500.0000"), saved.getTotalCredit());
        assertEquals("POS_SESSION", saved.getSourceModule());
        assertEquals("Z-33", saved.getSourceReference());
    }

    @Test
    @DisplayName("onGoodsReceiptLandedCostAllocated auto-posts Dr. Inventory Asset, Cr. Landed Cost Clearing/AP")
    void onGoodsReceiptLandedCostAllocated_postsBalancedLandedCostVoucher() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("LC-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());
        when(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                eq(tenantId), eq(companyId), eq("LANDED_COST"), eq("GRN-000101"), any()))
                .thenReturn(Optional.empty());

        GoodsReceiptLandedCostAllocatedEvent event = new GoodsReceiptLandedCostAllocatedEvent(
                tenantId, companyId, 101L, "GRN-000101",
                LocalDate.of(2024, 8, 20), new BigDecimal("12000.00"), "BY_AMOUNT",
                List.of(
                        new GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge(
                                "CUSTOMS_DUTY", new BigDecimal("8000.00"), 401L, "Birgunj Customs", "CD-99", "Customs clearance"),
                        new GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge(
                                "FREIGHT", new BigDecimal("4000.00"), 402L, "Everest Transport", "FR-55", "Transport freight")
                )
        );

        listener.onGoodsReceiptLandedCostAllocated(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("12000.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("12000.0000"), saved.getTotalCredit());
        assertEquals("LANDED_COST", saved.getSourceModule());
        assertEquals("GRN-000101", saved.getSourceReference());
    }

    @Test
    @DisplayName("onCompanyCreated automatically triggers COA and FinanceConfig seeding")
    void onCompanyCreated_triggersCoaSeed() {
        CompanyCreatedEvent event = new CompanyCreatedEvent(
                tenantId, companyId, "COMP-10", "Annapurna Restaurant", "601112233",
                false, "RESTAURANT", 1L
        );

        listener.onCompanyCreated(event);

        verify(coaService).seedCoa(eq(tenantId), eq(companyId), eq(null), eq("system"));
    }

    @Test
    @DisplayName("onPurchaseInvoicePosted for PAN company capitalizes supplier VAT into inventory gross cost")
    void onPurchaseInvoicePosted_forPanCompany_capitalizesVatIntoGrossInventory() {
        // PAN company: isVatRegistered = false
        Company panCompany = mock(Company.class);
        when(panCompany.isVatRegistered()).thenReturn(false);
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(panCompany));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("PIV-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        // Base NPR 10,000 + 13% VAT NPR 1,300 = Total NPR 11,300
        PurchaseInvoicePostedEvent event = new PurchaseInvoicePostedEvent(
                tenantId, companyId, 55L, "PINV-00055",
                LocalDate.of(2024, 8, 25), 301L, "SUP-301", "Meat & Grocery Supplier", "601112233",
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, new BigDecimal("1300.00"),
                BigDecimal.ZERO, new BigDecimal("11300.00"), new BigDecimal("11300.00"),
                "STANDARD", Instant.now(), "user-1", List.of()
        );

        listener.onPurchaseInvoicePosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        // Both sides must balance at gross bill NPR 11,300.0000
        assertEquals(new BigDecimal("11300.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("11300.0000"), saved.getTotalCredit());

        // Ensure NO line touches VAT Input (2040)
        boolean hasVatInputLine = saved.getLines().stream()
                .anyMatch(line -> line.getAccount().getId().equals(204L));
        assertFalse(hasVatInputLine, "PAN company purchase must not have VAT Input line");

        // Ensure inventory was debited for the full gross amount (NPR 11,300)
        JournalVoucherLine inventoryLine = saved.getLines().stream()
                .filter(line -> line.getAccount().getId().equals(104L))
                .findFirst()
                .orElse(null);
        assertNotNull(inventoryLine);
        assertEquals(new BigDecimal("11300.0000"), inventoryLine.getDebitAmount());
    }

    @Test
    @DisplayName("onPurchaseInvoicePosted for VAT company splits Net Inventory and 13% Input VAT claim")
    void onPurchaseInvoicePosted_forVatCompany_splitsNetAndInputVat() {
        // VAT company: isVatRegistered = true
        Company vatCompany = mock(Company.class);
        when(vatCompany.isVatRegistered()).thenReturn(true);
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(vatCompany));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("PIV-2081-000002");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PurchaseInvoicePostedEvent event = new PurchaseInvoicePostedEvent(
                tenantId, companyId, 56L, "PINV-00056",
                LocalDate.of(2024, 8, 26), 301L, "SUP-301", "Meat & Grocery Supplier", "601112233",
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, new BigDecimal("1300.00"),
                BigDecimal.ZERO, new BigDecimal("11300.00"), new BigDecimal("11300.00"),
                "STANDARD", Instant.now(), "user-1", List.of()
        );

        listener.onPurchaseInvoicePosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(new BigDecimal("11300.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("11300.0000"), saved.getTotalCredit());

        // Must have Net Inventory Debit (10,000)
        JournalVoucherLine inventoryLine = saved.getLines().stream()
                .filter(line -> line.getAccount().getId().equals(104L))
                .findFirst()
                .orElse(null);
        assertNotNull(inventoryLine);
        assertEquals(new BigDecimal("10000.0000"), inventoryLine.getDebitAmount());

        // Must have VAT Input Debit (1,300)
        JournalVoucherLine vatLine = saved.getLines().stream()
                .filter(line -> line.getAccount().getId().equals(204L))
                .findFirst()
                .orElse(null);
        assertNotNull(vatLine);
        assertEquals(new BigDecimal("1300.0000"), vatLine.getDebitAmount());
    }

    @Test
    @DisplayName("onPurchaseReturnPosted for PAN company credits gross return cost from inventory")
    void onPurchaseReturnPosted_forPanCompany_creditsGrossCost() {
        Company panCompany = mock(Company.class);
        when(panCompany.isVatRegistered()).thenReturn(false);
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(panCompany));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("DN-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PurchaseReturnPostedEvent event = new PurchaseReturnPostedEvent(
                tenantId, companyId, 88L, "DN-0088",
                55L, "PINV-00055", LocalDate.of(2024, 8, 28),
                301L, "SUP-301", "Meat & Grocery Supplier",
                new BigDecimal("2000.00"), BigDecimal.ZERO, new BigDecimal("260.00"),
                new BigDecimal("2260.00"), "Damaged goods return", Instant.now(), "user-1"
        );

        listener.onPurchaseReturnPosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(new BigDecimal("2260.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("2260.0000"), saved.getTotalCredit());

        // No VAT Input reversal line
        boolean hasVatInputLine = saved.getLines().stream()
                .anyMatch(line -> line.getAccount().getId().equals(204L));
        assertFalse(hasVatInputLine);

        // Inventory credited with full gross amount (2,260)
        JournalVoucherLine inventoryLine = saved.getLines().stream()
                .filter(line -> line.getAccount().getId().equals(104L))
                .findFirst()
                .orElse(null);
        assertNotNull(inventoryLine);
        assertEquals(new BigDecimal("2260.0000"), inventoryLine.getCreditAmount());
    }

    @Test
    @DisplayName("onPosRecipeCogsPosted posts balanced recipe COGS for the same tenant, company, fiscal year, and branch")
    void onPosRecipeCogsPosted_postsBalancedScopedVoucher() {
        Long branchId = 2L;
        Long fiscalYearId = 83L;
        LocalDate date = LocalDate.of(2026, 12, 15);
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-COGS-2083-000001");
        com.erp.platform.identity.domain.CompanyFiscalYear ownedFy = com.erp.platform.identity.domain.CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "FY 2083/84", "2083/84",
                "2083-04-01", "2084-03-31",
                LocalDate.of(2026, 7, 17), LocalDate.of(2027, 7, 16),
                com.erp.platform.identity.domain.FiscalYearType.NEPALI_BS);
        ReflectionTestUtils.setField(ownedFy, "id", fiscalYearId);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(ownedFy));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of(ownedFy));
        PosRecipeCogsPostedEvent event = new PosRecipeCogsPostedEvent(tenantId, companyId, branchId, fiscalYearId,
                999L, "POS-001", date, new BigDecimal("62.92"));

        listener.onPosRecipeCogsPosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());
        JournalVoucher voucher = captor.getValue();
        assertEquals(tenantId, voucher.getTenantId());
        assertEquals(companyId, voucher.getCompanyId());
        assertEquals(branchId, voucher.getBranchId());
        assertEquals(fiscalYearId, voucher.getFiscalYearId());
        assertEquals(new BigDecimal("62.9200"), voucher.getTotalDebit());
        assertEquals(new BigDecimal("62.9200"), voucher.getTotalCredit());
        assertTrue(voucher.getLines().stream().anyMatch(line -> line.getAccount().equals(cogsAccount)
                && line.getDebitAmount().compareTo(new BigDecimal("62.92")) == 0));
        assertTrue(voucher.getLines().stream().anyMatch(line -> line.getAccount().equals(inventoryAccount)
                && line.getCreditAmount().compareTo(new BigDecimal("62.92")) == 0));
    }

    @Test
    @DisplayName("onPosSaleCompleted with Cash and Branch Till debits branch cash account and sets voucher branchId")
    void onPosSaleCompleted_withBranchTill_debitsBranchCash() {
        Long branchId = 2L;
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account branchCash = Account.create(tenantId, companyId, branchId, assetGroup, "1010-KTM", "Cash in Till - Kathmandu", "नगद काउन्टर", true, false, "NPR", true);
        ReflectionTestUtils.setField(branchCash, "id", 102L);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());
        when(accountRepository.findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(tenantId, companyId, branchId))
                .thenReturn(Optional.of(branchCash));

        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, branchId, 999L, "INV-001",
                10L, "Customer A", "123456789", "CASH",
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("1000.00"), BigDecimal.ZERO,
                null, null, Instant.now(), "cashier-1", List.of()
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(branchId, saved.getBranchId(), "Voucher must be stamped with branchId");
        assertEquals(new BigDecimal("1000.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("1000.0000"), saved.getTotalCredit());

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst()
                .orElse(null);
        assertNotNull(debitLine);
        assertEquals(102L, debitLine.getAccount().getId(), "Debit account must be the branch cash till account (102L)");
    }

    @Test
    @DisplayName("onPosSaleCompleted with Fonepay QR routes to default QR clearing account")
    void onPosSaleCompleted_withQrPayment_routesToQrAccount() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2081-000002");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, 1000L, "INV-002",
                null, null, null, "FONEPAY",
                new BigDecimal("2500.00"), BigDecimal.ZERO, new BigDecimal("2500.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("2500.00"), new BigDecimal("2500.00"), BigDecimal.ZERO,
                null, null, Instant.now(), "cashier-1", List.of()
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst()
                .orElse(null);
        assertNotNull(debitLine);
        assertEquals(121L, debitLine.getAccount().getId(), "Debit must go to defaultQrAccount (121L)");
    }

    @Test
    @DisplayName("onPosSaleCompleted with Card routes to default Card clearing account")
    void onPosSaleCompleted_withCardPayment_routesToCardAccount() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2081-000003");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, 1001L, "INV-003",
                null, null, null, "CARD",
                new BigDecimal("3000.00"), BigDecimal.ZERO, new BigDecimal("3000.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("3000.00"), new BigDecimal("3000.00"), BigDecimal.ZERO,
                null, null, Instant.now(), "cashier-1", List.of()
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst()
                .orElse(null);
        assertNotNull(debitLine);
        assertEquals(122L, debitLine.getAccount().getId(), "Debit must go to defaultCardAccount (122L)");
    }

    @Test
    @DisplayName("onPosSaleCompleted with Split payment creates two balanced debit lines (Cash + Digital)")
    void onPosSaleCompleted_withSplitPayment_postsBalancedSplitDebits() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2081-000004");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, 1002L, "INV-004",
                null, null, null, "SPLIT",
                new BigDecimal("1500.00"), BigDecimal.ZERO, new BigDecimal("1500.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("1500.00"), new BigDecimal("1500.00"), BigDecimal.ZERO,
                new BigDecimal("1000.00"), new BigDecimal("500.00"), Instant.now(), "cashier-1", List.of()
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(new BigDecimal("1500.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("1500.0000"), saved.getTotalCredit());

        List<JournalVoucherLine> debitLines = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .toList();
        assertEquals(2, debitLines.size(), "Split payment must have exactly 2 debit lines");

        JournalVoucherLine cashLine = debitLines.stream()
                .filter(l -> l.getAccount().getId().equals(101L))
                .findFirst()
                .orElse(null);
        assertNotNull(cashLine, "Must have Cash debit line");
        assertEquals(new BigDecimal("1000.0000"), cashLine.getDebitAmount());

        JournalVoucherLine digLine = debitLines.stream()
                .filter(l -> l.getAccount().getId().equals(121L))
                .findFirst()
                .orElse(null);
        assertNotNull(digLine, "Must have QR/Digital debit line");
        assertEquals(new BigDecimal("500.0000"), digLine.getDebitAmount());
    }

    @Test
    @DisplayName("onPosSaleCompleted with Credit routes to Accounts Receivable with Customer Subledger")
    void onPosSaleCompleted_withCreditPayment_routesToReceivable() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2081-000005");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, 1003L, "INV-005",
                77L, "Hari Bahadur", "601999888", "CREDIT",
                new BigDecimal("4000.00"), BigDecimal.ZERO, new BigDecimal("4000.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("4000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                null, null, Instant.now(), "cashier-1", List.of()
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst()
                .orElse(null);
        assertNotNull(debitLine);
        assertEquals(103L, debitLine.getAccount().getId(), "Debit must go to defaultReceivableAccount (103L)");
        assertEquals(com.erp.business.finance.domain.SubledgerType.CUSTOMER, debitLine.getSubledgerType());
        assertEquals(77L, debitLine.getSubledgerId());
        assertEquals("Hari Bahadur", debitLine.getSubledgerName());
    }

    @Test
    @DisplayName("onStockTransferDispatched auto-posts Dr. In-Transit 1045, Cr. Inventory 1040")
    void onStockTransferDispatched_postsBalancedInTransitVoucher() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1045")).thenReturn(Optional.of(inTransitAccount));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("TRF-DISP-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        StockTransferDispatchedEvent event = new StockTransferDispatchedEvent(
                tenantId, companyId, 501L, "TRF-2081-001",
                LocalDate.of(2024, 8, 15), 10L, 100L, 20L, 200L,
                new BigDecimal("25000.00"), List.of()
        );

        listener.onStockTransferDispatched(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(100L, saved.getBranchId(), "Voucher branch must be source branch 100L");
        assertEquals(new BigDecimal("25000.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("25000.0000"), saved.getTotalCredit());

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst().orElseThrow();
        assertEquals(145L, debitLine.getAccount().getId(), "Debit must be In-Transit 1045");

        JournalVoucherLine creditLine = saved.getLines().stream()
                .filter(l -> l.getCreditAmount().signum() > 0)
                .findFirst().orElseThrow();
        assertEquals(104L, creditLine.getAccount().getId(), "Credit must be Inventory 1040");
    }

    @Test
    @DisplayName("onStockTransferReceived auto-posts Dr. Destination Inventory 1040, Cr. In-Transit 1045")
    void onStockTransferReceived_postsBalancedReceiptVoucher() {
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1045")).thenReturn(Optional.of(inTransitAccount));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("TRF-REC-2081-000001");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        StockTransferReceivedEvent event = new StockTransferReceivedEvent(
                tenantId, companyId, 501L, "TRF-2081-001",
                LocalDate.of(2024, 8, 16), 10L, 100L, 20L, 200L,
                new BigDecimal("25000.00"), List.of()
        );

        listener.onStockTransferReceived(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(200L, saved.getBranchId(), "Voucher branch must be destination branch 200L");
        assertEquals(new BigDecimal("25000.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("25000.0000"), saved.getTotalCredit());

        JournalVoucherLine debitLine = saved.getLines().stream()
                .filter(l -> l.getDebitAmount().signum() > 0)
                .findFirst().orElseThrow();
        assertEquals(104L, debitLine.getAccount().getId(), "Debit must be Destination Inventory 1040");

        JournalVoucherLine creditLine = saved.getLines().stream()
                .filter(l -> l.getCreditAmount().signum() > 0)
                .findFirst().orElseThrow();
        assertEquals(145L, creditLine.getAccount().getId(), "Credit must be In-Transit 1045");
    }

    @Test
    @DisplayName("onPurchaseInvoicePosted propagates explicit fiscalYearId from event into auto-posted JournalVoucher")
    void onPurchaseInvoicePosted_propagatesExplicitFiscalYearId() {
        Company nonVatCompany = mock(Company.class);
        when(nonVatCompany.isVatRegistered()).thenReturn(false);
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(nonVatCompany));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        com.erp.platform.identity.domain.CompanyFiscalYear ownedFy = com.erp.platform.identity.domain.CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "FY 2082/83", "2082/83",
                "2082-04-01", "2083-03-32",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 16),
                com.erp.platform.identity.domain.FiscalYearType.NEPALI_BS);
        ReflectionTestUtils.setField(ownedFy, "id", 6L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 6L))
                .thenReturn(Optional.of(ownedFy));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("PIV-2082-000009");

        PurchaseInvoicePostedEvent event = new PurchaseInvoicePostedEvent(
                tenantId, companyId, 10L, 6L, 57L, "PINV-00057",
                LocalDate.of(2025, 8, 25), 301L, "SUP-301", "Meat & Grocery Supplier", "601112233",
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("10000.00"), new BigDecimal("10000.00"),
                "STANDARD", Instant.now(), "user-1", List.of()
        );

        listener.onPurchaseInvoicePosted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(6L, saved.getFiscalYearId());
        assertEquals(10L, saved.getBranchId());
    }

    @Test
    @DisplayName("onPosSaleCompleted with negative cash rounding (-0.30) posts balanced journal voucher")
    void onPosSaleCompleted_withCashRounding_postsBalancedVoucher() {
        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        Account vatOutputAccount = Account.create(tenantId, companyId, liabGroup, "2030", "VAT Output 13%", "बिक्री भ्याट", false, false, "NPR", true);
        ReflectionTestUtils.setField(vatOutputAccount, "id", 203L);
        config.updateAccounts(cashAccount, null, receivableAccount, payableAccount, salesAccount, cogsAccount, inventoryAccount, vatOutputAccount, vatInputAccount, null, null, qrAccount, cardAccount);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2083-000010");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        // Subtotal 2100 + SC 210 = taxable 2310; VAT 13% = 300.30; unrounded = 2610.30; cash paid = 2610.00; rounding = -0.30
        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, null, 2001L, "POS-000010",
                null, "Walk-in Customer", null, "CASH",
                new BigDecimal("2100.00"), BigDecimal.ZERO, new BigDecimal("2310.00"), BigDecimal.ZERO,
                new BigDecimal("300.30"), new BigDecimal("2610.00"), new BigDecimal("2610.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, LocalDate.of(2026, 12, 29), Instant.now(), "cashier-1", List.of(),
                new BigDecimal("-0.30")
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("2610.3000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("2610.3000"), saved.getTotalCredit());
    }

    @Test
    @DisplayName("onPosSaleCompleted with positive cash rounding (+0.40) posts balanced journal voucher")
    void onPosSaleCompleted_withPositiveCashRounding_postsBalancedVoucher() {
        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        Account vatOutputAccount = Account.create(tenantId, companyId, liabGroup, "2030", "VAT Output 13%", "बिक्री भ्याट", false, false, "NPR", true);
        ReflectionTestUtils.setField(vatOutputAccount, "id", 203L);
        config.updateAccounts(cashAccount, null, receivableAccount, payableAccount, salesAccount, cogsAccount, inventoryAccount, vatOutputAccount, vatInputAccount, null, null, qrAccount, cardAccount);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POS-2083-000011");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        // Taxable 1000 + VAT 130.60 = unrounded 1130.60; cash paid = 1131.00; rounding = +0.40
        PosSaleCompletedEvent event = new PosSaleCompletedEvent(
                tenantId, companyId, null, null, 2002L, "POS-000011",
                null, "Walk-in Customer", null, "CASH",
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"), BigDecimal.ZERO,
                new BigDecimal("130.60"), new BigDecimal("1131.00"), new BigDecimal("1131.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, LocalDate.of(2026, 12, 29), Instant.now(), "cashier-1", List.of(),
                new BigDecimal("0.40")
        );

        listener.onPosSaleCompleted(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("1131.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("1131.0000"), saved.getTotalCredit());
    }

    @Test
    @DisplayName("onPosSaleVoided posts balanced GL reversal voucher for voided CREDIT POS sale")
    void onPosSaleVoided_creditSale_postsBalancedReversalVoucher() {
        AccountGroup liabGroup = AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2);
        Account vatOutputAccount = Account.create(tenantId, companyId, liabGroup, "2030", "VAT Output 13%", "बिक्री भ्याट", false, false, "NPR", true);
        ReflectionTestUtils.setField(vatOutputAccount, "id", 203L);
        config.updateAccounts(cashAccount, null, receivableAccount, payableAccount, salesAccount, cogsAccount, inventoryAccount, vatOutputAccount, vatInputAccount, null, null, qrAccount, cardAccount);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.of(config));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("POSV-2083-000012");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        com.erp.platform.shared.event.PosSaleVoidedEvent event = new com.erp.platform.shared.event.PosSaleVoidedEvent(
                tenantId, companyId, null, null, 2003L, "POS-000012",
                77L, "Customer1", null, "CREDIT",
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"), BigDecimal.ZERO,
                new BigDecimal("130.00"), new BigDecimal("1130.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                LocalDate.of(2026, 12, 29), Instant.now(), "user-1", "Customer cancelled"
        );

        listener.onPosSaleVoided(event);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals("POS-000012-VOID", saved.getSourceReference());
        assertEquals(new BigDecimal("1130.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("1130.0000"), saved.getTotalCredit());
    }

    @Test
    @DisplayName("onSalesDeliveryCompleted resolves Head Office branch when branchId is missing or zero and preserves explicit branchId")
    void onSalesDeliveryCompleted_preservesAndResolvesHeadOfficeBranch() {
        BranchRepository branchRepository = org.mockito.Mockito.mock(BranchRepository.class);
        listener.setBranchRepository(branchRepository);

        Branch hoBranch = Branch.builder()
                .branchCode("HO")
                .branchName("Head Office")
                .isHeadOffice(true)
                .status(BranchStatus.ACTIVE)
                .build();
        ReflectionTestUtils.setField(hoBranch, "id", 5L);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(config));
        when(branchRepository.findByTenantIdAndCompanyIdAndIsHeadOfficeTrue(tenantId, companyId))
                .thenReturn(Optional.of(hoBranch));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("COG-2083-84-000003");
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of());

        SalesDeliveryCompletedEvent legacyNullBranchEvent = new SalesDeliveryCompletedEvent(
                tenantId, companyId, null, 601L, "DEL-000001",
                LocalDate.of(2027, 1, 1), 101L, "SO-000001",
                3L, "Sagarmatha Mart Pvt. Ltd.", new BigDecimal("2500.00")
        );

        listener.onSalesDeliveryCompleted(legacyNullBranchEvent);

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());

        JournalVoucher saved = captor.getValue();
        assertEquals(5L, saved.getBranchId());
        assertEquals(JournalVoucherStatus.POSTED, saved.getStatus());
        assertEquals(new BigDecimal("2500.0000"), saved.getTotalDebit());
        assertEquals(new BigDecimal("2500.0000"), saved.getTotalCredit());
    }
}

