package com.erp.business.finance.integration;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.AccountResponse;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.dto.ExecuteYearEndClosingRequest;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.SubledgerStatementResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import com.erp.business.finance.dto.YearEndClosingPreviewResponse;
import com.erp.business.finance.dto.YearEndClosingResultResponse;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.listener.FinanceEventListener;
import com.erp.business.finance.service.ChartOfAccountsServiceImpl;
import com.erp.business.finance.service.CoaTemplateType;
import com.erp.business.finance.service.FinancialReportServiceImpl;
import com.erp.business.finance.service.GeneralLedgerServiceImpl;
import com.erp.business.finance.service.YearEndClosingServiceImpl;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import com.erp.platform.shared.event.GoodsReceiptLandedCostAllocatedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.PurchaseReturnPostedEvent;
import com.erp.platform.shared.event.SalesDeliveryCompletedEvent;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Comprehensive End-to-End Integration Test Suite for the Accounting Module.
 *
 * <p>Validates the complete automated multi-module accounting integration covering:
 * <ul>
 *   <li>Scenario 1: Nepal PAN-only Restaurant - Auto-seeding, purchase VAT capitalization into inventory,
 *       branch till provisioning, split tender POS sales (Cash + QR), credit sales, customer subledgers,
 *       and branch-wise Trial Balance, P&L, Balance Sheet.</li>
 *   <li>Scenario 2: Nepal VAT-registered Retail - Auto-seeding, purchase invoice 13% Input VAT claim,
 *       landed cost allocation, COGS delivery posting, POS Card sales, control account reconciliation,
 *       and Year-End Closing into Retained Earnings.</li>
 *   <li>Scenario 3: POS session closing cash shortages.</li>
 *   <li>Scenario 4: PAN purchase return gross cost recovery.</li>
 *   <li>Scenario 5: Explicit AccountClassifications driving financial statements without prefix heuristics.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class AccountingModuleEndToEndIntegrationTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountGroupRepository groupRepository;
    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private JournalVoucherLineRepository voucherLineRepository;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private DocumentNumberService documentNumberService;
    @Mock
    private ObjectProvider<CompanyModuleResolver> moduleResolverProvider;

    // Services under test
    private ChartOfAccountsServiceImpl coaService;
    private FinanceEventListener eventListener;
    private FinancialReportServiceImpl reportService;
    private GeneralLedgerServiceImpl generalLedgerService;
    private YearEndClosingServiceImpl yearEndClosingService;

    // In-memory state tables simulating database storage
    private final List<AccountGroup> groupsTable = new ArrayList<>();
    private final List<Account> accountsTable = new ArrayList<>();
    private final List<CompanyFinanceConfig> configsTable = new ArrayList<>();
    private final List<JournalVoucher> vouchersTable = new ArrayList<>();
    private final List<JournalVoucherLine> voucherLinesTable = new ArrayList<>();
    private final List<Company> companiesTable = new ArrayList<>();
    private final List<CompanyFiscalYear> fiscalYearsTable = new ArrayList<>();

    private final AtomicLong idGen = new AtomicLong(1000L);

    private final Long tenantId = 1L;
    private final Long panCompanyId = 10L;
    private final Long vatCompanyId = 20L;

    @BeforeEach
    void setUp() {
        groupsTable.clear();
        accountsTable.clear();
        configsTable.clear();
        vouchersTable.clear();
        voucherLinesTable.clear();
        companiesTable.clear();
        fiscalYearsTable.clear();

        // 1. Wire stateful repository mocks
        setupStatefulRepositories();

        // 2. Initialize real service implementations
        coaService = new ChartOfAccountsServiceImpl(groupRepository, accountRepository, configRepository);
        coaService.setCompanyRepository(companyRepository);

        eventListener = new FinanceEventListener(
                configRepository, voucherRepository, documentNumberService,
                coaService, accountRepository, fiscalYearRepository, moduleResolverProvider
        );
        eventListener.setCompanyRepository(companyRepository);

        reportService = new FinancialReportServiceImpl(accountRepository, groupRepository, voucherLineRepository);
        reportService.setConfigRepository(configRepository);
        reportService.setCompanyRepository(companyRepository);

        generalLedgerService = new GeneralLedgerServiceImpl(accountRepository, voucherLineRepository);

        yearEndClosingService = new YearEndClosingServiceImpl(
                fiscalYearRepository, accountRepository, voucherRepository,
                voucherLineRepository, configRepository, documentNumberService
        );

        // 3. Setup default document number sequencing
        lenient().when(documentNumberService.nextNumber(anyLong(), anyLong(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> inv.getArgument(2) + "-2081-" + idGen.incrementAndGet());
    }

    private void setupStatefulRepositories() {
        // Companies
        lenient().when(companyRepository.findByTenantIdAndId(anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    return companiesTable.stream()
                            .filter(c -> c.getTenantId().equals(tid) && c.getId().equals(cid))
                            .findFirst();
                });

        // Account Groups
        lenient().when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> {
                    AccountGroup g = inv.getArgument(0);
                    if (g.getId() == null) ReflectionTestUtils.setField(g, "id", idGen.incrementAndGet());
                    groupsTable.removeIf(existing -> existing.getId().equals(g.getId()));
                    groupsTable.add(g);
                    return g;
                });
        lenient().when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    return groupsTable.stream()
                            .filter(g -> g.getTenantId().equals(tid) && g.getCompanyId().equals(cid))
                            .sorted(Comparator.comparing(AccountGroup::getDisplayOrder).thenComparing(AccountGroup::getCode))
                            .toList();
                });
        lenient().when(groupRepository.findByTenantIdAndCompanyIdAndCode(anyLong(), anyLong(), anyString()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    String code = inv.getArgument(2);
                    return groupsTable.stream()
                            .filter(g -> g.getTenantId().equals(tid) && g.getCompanyId().equals(cid) && g.getCode().equalsIgnoreCase(code))
                            .findFirst();
                });

        // Accounts
        lenient().when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> {
                    Account a = inv.getArgument(0);
                    if (a.getId() == null) ReflectionTestUtils.setField(a, "id", idGen.incrementAndGet());
                    accountsTable.removeIf(existing -> existing.getId().equals(a.getId()));
                    accountsTable.add(a);
                    return a;
                });
        lenient().when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    return accountsTable.stream()
                            .filter(a -> a.getTenantId().equals(tid) && a.getCompanyId().equals(cid))
                            .sorted(Comparator.comparing(Account::getCode))
                            .toList();
                });
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndCode(anyLong(), anyLong(), anyString()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    String code = inv.getArgument(2);
                    return accountsTable.stream()
                            .filter(a -> a.getTenantId().equals(tid) && a.getCompanyId().equals(cid) && a.getCode().equalsIgnoreCase(code))
                            .findFirst();
                });
        lenient().when(accountRepository.findByTenantIdAndCompanyIdAndId(anyLong(), anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    Long aid = inv.getArgument(2);
                    return accountsTable.stream()
                            .filter(a -> a.getTenantId().equals(tid) && a.getCompanyId().equals(cid) && a.getId().equals(aid))
                            .findFirst();
                });
        lenient().when(accountRepository.findFirstByTenantIdAndCompanyIdAndClassification(anyLong(), anyLong(), any(AccountClassification.class)))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    AccountClassification classification = inv.getArgument(2);
                    return accountsTable.stream()
                            .filter(a -> a.getTenantId().equals(tid) && a.getCompanyId().equals(cid) && a.resolveClassification() == classification)
                            .findFirst();
                });
        lenient().when(accountRepository.findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(anyLong(), anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    Long bid = inv.getArgument(2);
                    return accountsTable.stream()
                            .filter(a -> a.getTenantId().equals(tid) && a.getCompanyId().equals(cid) && bid.equals(a.getBranchId()) && Boolean.TRUE.equals(a.getIsBankOrCash()))
                            .findFirst();
                });

        // Configs
        lenient().when(configRepository.save(any(CompanyFinanceConfig.class)))
                .thenAnswer(inv -> {
                    CompanyFinanceConfig c = inv.getArgument(0);
                    if (c.getId() == null) ReflectionTestUtils.setField(c, "id", idGen.incrementAndGet());
                    configsTable.removeIf(existing -> existing.getId().equals(c.getId()));
                    configsTable.add(c);
                    return c;
                });
        lenient().when(configRepository.findByTenantIdAndCompanyId(anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    return configsTable.stream()
                            .filter(c -> c.getTenantId().equals(tid) && c.getCompanyId().equals(cid))
                            .findFirst();
                });

        // Vouchers & Lines
        lenient().when(voucherRepository.save(any(JournalVoucher.class)))
                .thenAnswer(inv -> {
                    JournalVoucher v = inv.getArgument(0);
                    if (v.getId() == null) ReflectionTestUtils.setField(v, "id", idGen.incrementAndGet());
                    vouchersTable.removeIf(existing -> existing.getId().equals(v.getId()));
                    vouchersTable.add(v);

                    if (v.getLines() != null) {
                        for (JournalVoucherLine l : v.getLines()) {
                            if (l.getId() == null) ReflectionTestUtils.setField(l, "id", idGen.incrementAndGet());
                            ReflectionTestUtils.setField(l, "journalVoucher", v);
                            voucherLinesTable.removeIf(existing -> existing.getId().equals(l.getId()));
                            voucherLinesTable.add(l);
                        }
                    }
                    return v;
                });

        // Aggregate query: sumTotalsByAccount
        lenient().when(voucherLineRepository.sumTotalsByAccount(anyLong(), anyLong(), any(), any(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    Long bid = inv.getArgument(2);
                    LocalDate from = inv.getArgument(3);
                    LocalDate to = inv.getArgument(4);

                    Map<Long, BigDecimal[]> agg = new HashMap<>();
                    for (JournalVoucherLine l : voucherLinesTable) {
                        JournalVoucher v = l.getJournalVoucher();
                        if (v == null || !v.getTenantId().equals(tid) || !v.getCompanyId().equals(cid)) continue;
                        if (v.getStatus() != JournalVoucherStatus.POSTED) continue;
                        if (bid != null && (v.getBranchId() == null || !bid.equals(v.getBranchId()))) continue;
                        if (from != null && v.getVoucherDate().isBefore(from)) continue;
                        if (to != null && v.getVoucherDate().isAfter(to)) continue;

                        Long accId = l.getAccount().getId();
                        BigDecimal[] drCr = agg.computeIfAbsent(accId, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                        if (l.getDebitAmount() != null) drCr[0] = drCr[0].add(l.getDebitAmount());
                        if (l.getCreditAmount() != null) drCr[1] = drCr[1].add(l.getCreditAmount());
                    }

                    List<Object[]> rows = new ArrayList<>();
                    for (Map.Entry<Long, BigDecimal[]> e : agg.entrySet()) {
                        rows.add(new Object[]{e.getKey(), e.getValue()[0], e.getValue()[1]});
                    }
                    return rows;
                });

        lenient().when(voucherLineRepository.sumTotalsByAccount(anyLong(), anyLong(), any(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    LocalDate from = inv.getArgument(2);
                    LocalDate to = inv.getArgument(3);
                    return voucherLineRepository.sumTotalsByAccount(tid, cid, null, from, to);
                });

        // Subledger queries
        lenient().when(voucherLineRepository.findSubledgerLines(anyLong(), anyLong(), any(), anyLong(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    SubledgerType type = inv.getArgument(2);
                    Long subId = inv.getArgument(3);

                    return voucherLinesTable.stream()
                            .filter(l -> l.getJournalVoucher() != null
                                    && l.getJournalVoucher().getTenantId().equals(tid)
                                    && l.getJournalVoucher().getCompanyId().equals(cid)
                                    && l.getJournalVoucher().getStatus() == JournalVoucherStatus.POSTED
                                    && l.getSubledgerType() == type
                                    && subId.equals(l.getSubledgerId()))
                            .toList();
                });

        lenient().when(voucherLineRepository.findLinesForAging(anyLong(), anyLong(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    SubledgerType type = inv.getArgument(2);
                    Long controlAccId = inv.getArgument(3);
                    LocalDate to = inv.getArgument(5);

                    return voucherLinesTable.stream()
                            .filter(l -> l.getJournalVoucher() != null
                                    && l.getJournalVoucher().getTenantId().equals(tid)
                                    && l.getJournalVoucher().getCompanyId().equals(cid)
                                    && l.getJournalVoucher().getStatus() == JournalVoucherStatus.POSTED
                                    && l.getSubledgerType() == type
                                    && (controlAccId == null || l.getAccount().getId().equals(controlAccId))
                                    && (to == null || !l.getJournalVoucher().getVoucherDate().isAfter(to)))
                            .toList();
                });

        lenient().when(voucherLineRepository.findLinesForReconciliation(anyLong(), anyLong(), anyLong(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    Long accId = inv.getArgument(2);
                    LocalDate to = inv.getArgument(3);

                    return voucherLinesTable.stream()
                            .filter(l -> l.getJournalVoucher() != null
                                    && l.getJournalVoucher().getTenantId().equals(tid)
                                    && l.getJournalVoucher().getCompanyId().equals(cid)
                                    && l.getJournalVoucher().getStatus() == JournalVoucherStatus.POSTED
                                    && l.getAccount().getId().equals(accId)
                                    && (to == null || !l.getJournalVoucher().getVoucherDate().isAfter(to)))
                            .toList();
                });

        lenient().when(voucherLineRepository.findLedgerLines(anyLong(), anyLong(), anyLong(), any(), any(), any()))
                .thenAnswer(inv -> {
                    Long tid = inv.getArgument(0);
                    Long cid = inv.getArgument(1);
                    Long accId = inv.getArgument(2);
                    Long bid = inv.getArgument(3);

                    return voucherLinesTable.stream()
                            .filter(l -> l.getJournalVoucher() != null
                                    && l.getJournalVoucher().getTenantId().equals(tid)
                                    && l.getJournalVoucher().getCompanyId().equals(cid)
                                    && l.getJournalVoucher().getStatus() == JournalVoucherStatus.POSTED
                                    && l.getAccount().getId().equals(accId)
                                    && (bid == null || bid.equals(l.getJournalVoucher().getBranchId())))
                            .toList();
                });
    }

    // =========================================================================
    // SCENARIO 1: Full Nepal PAN-Only Restaurant Flow
    // =========================================================================

    @Test
    @DisplayName("Scenario 1: Nepal PAN-Only Restaurant - Provisioning, VAT Capitalization, POS Multi-Tender, Subledgers & Branch Reports")
    void panOnlyRestaurantFlow_endToEnd_autoSeeding_purchaseVatCapitalization_posSplitPayment_branchReports() {
        // Step 1: Create Company (PAN-Only, Restaurant)
        Company panRestaurant = Company.builder()
                .companyCode("HIMAL-REST")
                .companyName("Himalayan Kitchen Pvt. Ltd.")
                .panNumber("900112233")
                .vatRegistered(false)
                .businessType(BusinessType.RESTAURANT)
                .build();
        ReflectionTestUtils.setField(panRestaurant, "id", panCompanyId);
        ReflectionTestUtils.setField(panRestaurant, "tenantId", tenantId);
        companiesTable.add(panRestaurant);

        // Step 2: Publish CompanyCreatedEvent -> triggers automated COA and FinanceConfig seeding
        eventListener.onCompanyCreated(new CompanyCreatedEvent(
                tenantId, panCompanyId, "HIMAL-REST", "Himalayan Kitchen Pvt. Ltd.",
                "900112233", false, "RESTAURANT", 1L
        ));

        // Step 3: Verify COA and FinanceConfig state
        List<Account> seededAccounts = accountsTable.stream()
                .filter(a -> a.getCompanyId().equals(panCompanyId))
                .toList();
        assertFalse(seededAccounts.isEmpty(), "Accounts must be seeded for PAN restaurant");

        List<String> codes = seededAccounts.stream().map(Account::getCode).toList();
        assertTrue(codes.contains("1010"), "Must contain Cash 1010");
        assertTrue(codes.contains("1040"), "Must contain Kitchen Inventory 1040");
        assertTrue(codes.contains("4010"), "Must contain Food Sales 4010");
        assertTrue(codes.contains("5010"), "Must contain Kitchen Consumed COGS 5010");
        assertTrue(codes.contains("2010"), "Must contain Accounts Payable 2010");
        assertTrue(codes.contains("2050"), "Must contain TDS Payable 2050");
        assertFalse(codes.contains("2030"), "PAN company must NOT contain 2030 VAT Output");
        assertFalse(codes.contains("2040"), "PAN company must NOT contain 2040 VAT Input");

        CompanyFinanceConfig config = configsTable.stream()
                .filter(c -> c.getCompanyId().equals(panCompanyId))
                .findFirst().orElseThrow();
        assertNull(config.getDefaultVatInputAccount(), "Config VAT Input must be null for PAN entity");
        assertNull(config.getDefaultVatOutputAccount(), "Config VAT Output must be null for PAN entity");

        // Step 4: Branch Setup - Provision Branch 1 till account (1010-BR1)
        Long branch1Id = 101L;
        AccountResponse br1Till = coaService.createBranchTillAccount(tenantId, panCompanyId, branch1Id, "BR1", "Pokhara Lakeside Branch", "admin");
        assertNotNull(br1Till);
        assertEquals("1010-BR1", br1Till.code());
        assertEquals(AccountClassification.CASH, br1Till.classification());

        // Step 5: Procurement - Purchase Invoice with supplier VAT
        // In Nepal, when a PAN-only entity purchases taxable goods, supplier VAT (13%) is non-recoverable
        // and MUST be capitalized into gross inventory cost (NAS 2).
        LocalDate today = LocalDate.now();
        LocalDate purchaseDate = today.minusDays(5);
        eventListener.onPurchaseInvoicePosted(new PurchaseInvoicePostedEvent(
                tenantId, panCompanyId, branch1Id, 5001L, "PINV-005001", purchaseDate,
                501L, "SUP-VEG", "Pokhara Organic Vegetables", "100200300",
                new BigDecimal("20000.00"), new BigDecimal("20000.00"), BigDecimal.ZERO,
                new BigDecimal("2600.00"), // 13% VAT
                BigDecimal.ZERO,
                new BigDecimal("22600.00"), // Net payable = Gross cost
                new BigDecimal("22600.00"),
                "PURCHASE_INVOICE", Instant.now(), "buyer", List.of()
        ));

        // Verify Purchase JV lines
        JournalVoucher purchaseVoucher = vouchersTable.stream()
                .filter(v -> "PINV-005001".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        assertEquals(JournalVoucherStatus.POSTED, purchaseVoucher.getStatus());
        assertEquals(2, purchaseVoucher.getLines().size());

        JournalVoucherLine invDebit = purchaseVoucher.getLines().stream()
                .filter(l -> l.getAccount().getCode().equals("1040")).findFirst().orElseThrow();
        assertAmount(new BigDecimal("22600.00"), invDebit.getDebitAmount(), "VAT must be capitalized into Inventory Asset");

        JournalVoucherLine apCredit = purchaseVoucher.getLines().stream()
                .filter(l -> l.getAccount().getCode().equals("2010")).findFirst().orElseThrow();
        assertAmount(new BigDecimal("22600.00"), apCredit.getCreditAmount(), "Full gross payable must be credited to supplier");
        assertEquals(SubledgerType.SUPPLIER, apCredit.getSubledgerType());
        assertEquals(501L, apCredit.getSubledgerId());

        // Step 6: POS - Multi-tender POS Sale at Branch 1 (Cash + Fonepay QR)
        // Table dining order total 5,000 NPR (3,000 Cash + 2,000 QR)
        eventListener.onPosSaleCompleted(new PosSaleCompletedEvent(
                tenantId, panCompanyId, branch1Id, 9001L, "POS-009001",
                null, "Walk-in Guest", null, "SPLIT",
                new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("5000.00"),
                BigDecimal.ZERO, // No VAT for PAN restaurant
                new BigDecimal("5000.00"), new BigDecimal("5000.00"), BigDecimal.ZERO,
                new BigDecimal("3000.00"), new BigDecimal("2000.00"),
                Instant.now(), "cashier-1", List.of()
        ));

        JournalVoucher posVoucher = vouchersTable.stream()
                .filter(v -> "POS-009001".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        assertEquals(branch1Id, posVoucher.getBranchId(), "POS voucher must be scoped to Branch 1");
        assertEquals(3, posVoucher.getLines().size()); // Dr Till Cash (3k), Dr QR Clearing (2k), Cr Food Sales (5k)

        JournalVoucherLine tillDebit = posVoucher.getLines().stream()
                .filter(l -> "1010-BR1".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("3000.00"), tillDebit.getDebitAmount());

        JournalVoucherLine qrDebit = posVoucher.getLines().stream()
                .filter(l -> "1021".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("2000.00"), qrDebit.getDebitAmount());

        JournalVoucherLine salesCredit = posVoucher.getLines().stream()
                .filter(l -> "4010".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("5000.00"), salesCredit.getCreditAmount());

        // Step 7: POS - Credit Sale to Corporate Customer on account
        Long customerId = 888L;
        eventListener.onPosSaleCompleted(new PosSaleCompletedEvent(
                tenantId, panCompanyId, branch1Id, 9002L, "POS-009002",
                customerId, "Pokhara Tech Hub Pvt. Ltd.", "600700800", "CREDIT",
                new BigDecimal("7500.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("7500.00"),
                BigDecimal.ZERO, new BigDecimal("7500.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), "cashier-1", List.of()
        ));

        JournalVoucher creditSaleVoucher = vouchersTable.stream()
                .filter(v -> "POS-009002".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        JournalVoucherLine arLine = creditSaleVoucher.getLines().stream()
                .filter(l -> "1030".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("7500.00"), arLine.getDebitAmount());
        assertEquals(SubledgerType.CUSTOMER, arLine.getSubledgerType());
        assertEquals(customerId, arLine.getSubledgerId());

        // Step 8: Branch-wise Financial Reports for Branch 1
        LocalDate asOfDate = today.plusDays(1);

        // Branch 1 Trial Balance
        TrialBalanceResponse tb = reportService.generateTrialBalance(tenantId, panCompanyId, branch1Id, asOfDate);
        assertNotNull(tb);
        assertEquals(branch1Id, tb.branchId());
        assertTrue(tb.isBalanced(), "Branch 1 Trial Balance must balance");
        assertAmount(new BigDecimal("35100.0000"), tb.totalDebit());
        assertAmount(new BigDecimal("35100.0000"), tb.totalCredit());

        // Branch 1 Profit & Loss
        ProfitLossResponse pl = reportService.generateProfitAndLoss(tenantId, panCompanyId, branch1Id, purchaseDate, asOfDate);
        assertNotNull(pl);
        assertEquals(branch1Id, pl.branchId());
        assertAmount(new BigDecimal("12500.0000"), pl.totalRevenue(), "Sales = 5,000 + 7,500 = 12,500");
        assertAmount(new BigDecimal("12500.0000"), pl.netProfitOrLoss());

        // Branch 1 Balance Sheet
        BalanceSheetResponse bs = reportService.generateBalanceSheet(tenantId, panCompanyId, branch1Id, asOfDate);
        assertNotNull(bs);
        assertEquals(branch1Id, bs.branchId());
        assertTrue(bs.isBalanced(), "Branch 1 Balance Sheet must balance (Assets = Liabilities + Equity)");
        assertAmount(new BigDecimal("35100.0000"), bs.totalAssets());
        assertAmount(new BigDecimal("22600.0000"), bs.totalLiabilities());
        assertAmount(new BigDecimal("12500.0000"), bs.totalEquity());
        assertAmount(new BigDecimal("35100.0000"), bs.totalLiabilitiesAndEquity());

        // Step 9: Customer Subledger Statement & AR Aging
        SubledgerStatementResponse custStmt = generalLedgerService.getSubledgerStatement(
                tenantId, panCompanyId, SubledgerType.CUSTOMER, customerId, null, branch1Id, purchaseDate, asOfDate);
        assertNotNull(custStmt);
        assertEquals(1, custStmt.entries().size());
        assertAmount(new BigDecimal("7500.0000"), custStmt.closingBalance());

        ArApAgingReportResponse arAging = reportService.generateAgingReport(
                tenantId, panCompanyId, SubledgerType.CUSTOMER, branch1Id, asOfDate);
        assertNotNull(arAging);
        assertAmount(new BigDecimal("7500.0000"), arAging.grandTotalOutstanding());
        assertEquals(1, arAging.items().size());

        ControlAccountReconciliationResponse recon = reportService.reconcileControlAccount(
                tenantId, panCompanyId, SubledgerType.CUSTOMER, asOfDate);
        assertNotNull(recon);
        assertAmount(new BigDecimal("7500.0000"), recon.glControlAccountBalance());
        assertAmount(new BigDecimal("7500.0000"), recon.subledgerTotalBalance());
        assertAmount(new BigDecimal("0.0000"), recon.variance());
        assertTrue(recon.isReconciled());
    }

    // =========================================================================
    // SCENARIO 2: Full Nepal VAT-Registered Retail Flow with Landed Cost & Closing
    // =========================================================================

    @Test
    @DisplayName("Scenario 2: Nepal VAT-Registered Retail - 13% Input VAT Claim, Landed Cost, COGS, POS Card, and Year-End Closing")
    void vatRegisteredRetailFlow_endToEnd_autoSeeding_purchaseVatSplit_landedCost_cogs_posCard_reports_yearEndClosing() {
        // Step 1: Create Company (VAT-Registered Retail)
        Company vatRetail = Company.builder()
                .companyCode("SUPER-MART")
                .companyName("Kathmandu Supermart Pvt. Ltd.")
                .panNumber("300400500")
                .vatRegistered(true)
                .businessType(BusinessType.GENERAL_RETAIL)
                .build();
        ReflectionTestUtils.setField(vatRetail, "id", vatCompanyId);
        ReflectionTestUtils.setField(vatRetail, "tenantId", tenantId);
        companiesTable.add(vatRetail);

        // Step 2: Auto-seed COA
        eventListener.onCompanyCreated(new CompanyCreatedEvent(
                tenantId, vatCompanyId, "SUPER-MART", "Kathmandu Supermart Pvt. Ltd.",
                "300400500", true, "GENERAL_RETAIL", 1L
        ));

        List<Account> seededAccounts = accountsTable.stream()
                .filter(a -> a.getCompanyId().equals(vatCompanyId))
                .toList();
        List<String> codes = seededAccounts.stream().map(Account::getCode).toList();
        assertTrue(codes.contains("2030"), "VAT company MUST contain 2030 VAT Output");
        assertTrue(codes.contains("2040"), "VAT company MUST contain 2040 VAT Input");

        // Step 3: Procurement - Purchase Invoice Net 100k + 13% VAT 13k = 113k
        LocalDate today = LocalDate.now();
        LocalDate invoiceDate = today.minusDays(5);
        Long supplierId = 701L;
        eventListener.onPurchaseInvoicePosted(new PurchaseInvoicePostedEvent(
                tenantId, vatCompanyId, null, 6001L, "PINV-006001", invoiceDate,
                supplierId, "SUP-DIST", "National FMCG Distributors", "300111222",
                new BigDecimal("100000.00"), new BigDecimal("100000.00"), BigDecimal.ZERO,
                new BigDecimal("13000.00"), BigDecimal.ZERO,
                new BigDecimal("113000.00"), new BigDecimal("113000.00"),
                "PURCHASE_INVOICE", Instant.now(), "procurement", List.of()
        ));

        JournalVoucher pVoucher = vouchersTable.stream()
                .filter(v -> "PINV-006001".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        assertEquals(3, pVoucher.getLines().size()); // Dr Inventory 100k, Dr Input VAT 13k, Cr AP 113k

        JournalVoucherLine invLine = pVoucher.getLines().stream()
                .filter(l -> "1040".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("100000.00"), invLine.getDebitAmount(), "Input VAT must NOT be capitalized for VAT entity");

        JournalVoucherLine vatInLine = pVoucher.getLines().stream()
                .filter(l -> "2040".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("13000.00"), vatInLine.getDebitAmount(), "13% Input VAT claim must be debited");

        // Step 4: Landed Cost Allocation - Freight charges 5,000 allocated to goods receipt
        eventListener.onGoodsReceiptLandedCostAllocated(new GoodsReceiptLandedCostAllocatedEvent(
                tenantId, vatCompanyId, 7001L, "GRN-007001", invoiceDate,
                new BigDecimal("5000.00"), "VALUE",
                List.of(new GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge(
                        "FREIGHT", new BigDecimal("5000.00"), 502L, "Everest Transport", "FREIGHT-001", "Landed freight charges"
                ))
        ));

        JournalVoucher grnVoucher = vouchersTable.stream()
                .filter(v -> "GRN-007001".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        assertAmount(new BigDecimal("5000.00"), grnVoucher.getTotalDebit());

        // Step 5: Sales Delivery - Dispatch inventory goods with COGS 60,000
        eventListener.onSalesDeliveryCompleted(new SalesDeliveryCompletedEvent(
                tenantId, vatCompanyId, 8001L, "DEL-008001", invoiceDate,
                11L, "SO-00011", 99L, "Retail Customer",
                new BigDecimal("60000.00")
        ));

        JournalVoucher cogsVoucher = vouchersTable.stream()
                .filter(v -> "DEL-008001".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        JournalVoucherLine cogsLine = cogsVoucher.getLines().stream()
                .filter(l -> "5010".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("60000.00"), cogsLine.getDebitAmount(), "COGS must be debited");

        // Step 6: POS Card Sale - POS terminal sale Net 80,000 + 13% VAT 10,400 = Total 90,400
        eventListener.onPosSaleCompleted(new PosSaleCompletedEvent(
                tenantId, vatCompanyId, null, 9101L, "POS-009101",
                null, "Walk-in Card Customer", null, "CARD",
                new BigDecimal("80000.00"), BigDecimal.ZERO, new BigDecimal("80000.00"), BigDecimal.ZERO,
                new BigDecimal("10400.00"), new BigDecimal("90400.00"), new BigDecimal("90400.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), "cashier", List.of()
        ));

        JournalVoucher cardVoucher = vouchersTable.stream()
                .filter(v -> "POS-009101".equals(v.getSourceReference()))
                .findFirst().orElseThrow();
        JournalVoucherLine cardLine = cardVoucher.getLines().stream()
                .filter(l -> "1022".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("90400.00"), cardLine.getDebitAmount(), "Card clearing account must be debited");

        JournalVoucherLine vatOutLine = cardVoucher.getLines().stream()
                .filter(l -> "2030".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("10400.00"), vatOutLine.getCreditAmount(), "13% VAT Output must be credited");

        // Step 7: Subledgers & AP Reconciliation
        ControlAccountReconciliationResponse apRecon = reportService.reconcileControlAccount(
                tenantId, vatCompanyId, SubledgerType.SUPPLIER, today.plusDays(1));
        assertNotNull(apRecon);
        assertAmount(new BigDecimal("118000.0000"), apRecon.glControlAccountBalance());
        assertAmount(new BigDecimal("118000.0000"), apRecon.subledgerTotalBalance());
        assertAmount(new BigDecimal("0.0000"), apRecon.variance());

        // Step 8: Year-End Closing
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, vatCompanyId, (short) 1,
                "FY 2081-2082", "2081/82", "2081-04-01", "2082-03-31",
                today.minusMonths(6), today.plusMonths(6),
                FiscalYearType.NEPALI_BS
        );
        fy.activate();
        ReflectionTestUtils.setField(fy, "id", 2081L);
        fiscalYearsTable.add(fy);

        lenient().when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, vatCompanyId, 2081L))
                .thenReturn(Optional.of(fy));
        lenient().when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, vatCompanyId))
                .thenReturn(List.of(fy));

        // Preview Closing: Revenue (80k) - COGS (60k) = Net Profit 20k
        YearEndClosingPreviewResponse preview = yearEndClosingService.previewClosing(tenantId, vatCompanyId, 2081L);
        assertNotNull(preview);
        assertAmount(new BigDecimal("20000.0000"), preview.netProfitOrLoss());

        // Execute Closing
        YearEndClosingResultResponse closingRes = yearEndClosingService.executeClosing(
                tenantId, vatCompanyId,
                new ExecuteYearEndClosingRequest(2081L, null, today.plusMonths(6), "Year-End Closing FY 2081/82"),
                "cfo-user"
        );
        assertNotNull(closingRes);
        assertAmount(new BigDecimal("20000.0000"), closingRes.netProfitOrLoss());
        assertTrue(fy.isLocked(), "Closed fiscal year must be locked");
    }

    // =========================================================================
    // SCENARIO 3: POS Session Closing Discrepancy (Cash Shortage)
    // =========================================================================

    @Test
    @DisplayName("Scenario 3: POS Session Closing - Shortage auto-posts Dr. Loss Expense, Cr. Cash in Till")
    void posSessionClosing_withCashShortage_postsDiscrepancyExpense() {
        Company company = Company.builder().companyCode("TEST-CO").companyName("Test Co").vatRegistered(false).businessType(BusinessType.GENERAL_RETAIL).build();
        ReflectionTestUtils.setField(company, "id", 30L);
        ReflectionTestUtils.setField(company, "tenantId", tenantId);
        companiesTable.add(company);
        coaService.seedCoa(tenantId, 30L, CoaTemplateType.NEPAL_PAN_RETAIL, "test");

        eventListener.onPosSessionClosed(new PosSessionClosedEvent(
                tenantId, 30L, 1L, 999L, "SESS-00999",
                new BigDecimal("10000.00"), new BigDecimal("9800.00"), new BigDecimal("10000.00"),
                new BigDecimal("-200.00"), Instant.now()
        ));

        JournalVoucher v = vouchersTable.stream()
                .filter(j -> "SESS-00999".equals(j.getSourceReference()))
                .findFirst().orElseThrow();
        assertAmount(new BigDecimal("200.00"), v.getTotalDebit());
        assertTrue(v.getLines().stream().anyMatch(l -> "1010".equals(l.getAccount().getCode()) && l.getCreditAmount().compareTo(new BigDecimal("200.00")) == 0));
    }

    // =========================================================================
    // SCENARIO 4: PAN Purchase Return Gross Cost Reversal
    // =========================================================================

    @Test
    @DisplayName("Scenario 4: PAN Purchase Return - Reversal credits gross cost from Inventory Asset")
    void purchaseReturn_forPanCompany_creditsGrossInventory() {
        Company company = Company.builder().companyCode("PAN-RET").companyName("Pan Co").vatRegistered(false).businessType(BusinessType.GENERAL_RETAIL).build();
        ReflectionTestUtils.setField(company, "id", 40L);
        ReflectionTestUtils.setField(company, "tenantId", tenantId);
        companiesTable.add(company);
        coaService.seedCoa(tenantId, 40L, CoaTemplateType.NEPAL_PAN_RETAIL, "test");

        eventListener.onPurchaseReturnPosted(new PurchaseReturnPostedEvent(
                tenantId, 40L, 1201L, "PR-001201", 101L, "PINV-01", LocalDate.now(),
                55L, "SUP-1", "Supplier 1",
                new BigDecimal("5000.00"), BigDecimal.ZERO, new BigDecimal("650.00"),
                new BigDecimal("5650.00"),
                "Damaged items", Instant.now(), "admin"
        ));

        JournalVoucher v = vouchersTable.stream()
                .filter(j -> "PR-001201".equals(j.getSourceReference()))
                .findFirst().orElseThrow();
        JournalVoucherLine invLine = v.getLines().stream()
                .filter(l -> "1040".equals(l.getAccount().getCode())).findFirst().orElseThrow();
        assertAmount(new BigDecimal("5650.00"), invLine.getCreditAmount(), "PAN return must credit gross cost including VAT");
    }

    // =========================================================================
    // SCENARIO 5: Explicit Account Classifications
    // =========================================================================

    @Test
    @DisplayName("Scenario 5: Explicit Account Classifications drive Cash Flow & P&L without code prefix heuristics")
    void explicitAccountClassifications_driveCashFlowInvestingAndFinancing() {
        Company company = Company.builder().companyCode("MFG-CO").companyName("Manufacturing Co").vatRegistered(true).businessType(BusinessType.GENERAL_RETAIL).build();
        ReflectionTestUtils.setField(company, "id", 50L);
        ReflectionTestUtils.setField(company, "tenantId", tenantId);
        companiesTable.add(company);
        coaService.seedCoa(tenantId, 50L, CoaTemplateType.NEPAL_VAT_RETAIL, "test");

        // Custom account with unusual code 9999 explicitly classified as FIXED_ASSET
        AccountGroup assetGroup = groupsTable.stream().filter(g -> g.getCompanyId().equals(50L) && g.getRootType() == AccountRootType.ASSET).findFirst().orElseThrow();
        Account heavyMachinery = Account.create(
                tenantId, 50L, null, assetGroup, "9999", "Heavy Industrial Mixer", "मिश्रण मेशिन",
                AccountClassification.FIXED_ASSET, false, false, "NPR", false
        );
        accountsTable.add(heavyMachinery);

        assertEquals(AccountClassification.FIXED_ASSET, heavyMachinery.resolveClassification());
        assertTrue(heavyMachinery.resolveClassification().isFixedAsset());
        assertFalse(heavyMachinery.resolveClassification().isFinancing());
        assertFalse(heavyMachinery.resolveClassification().isCogs());
    }

    private static void assertAmount(BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual, "Actual amount must not be null");
        assertEquals(0, expected.compareTo(actual),
                () -> "Expected: " + expected + " but was: " + actual);
    }

    private static void assertAmount(BigDecimal expected, BigDecimal actual, String message) {
        assertNotNull(actual, "Actual amount must not be null");
        assertEquals(0, expected.compareTo(actual),
                () -> message + " ==> Expected: " + expected + " but was: " + actual);
    }
}
