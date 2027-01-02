package com.erp.platform.monolith;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.inventory.categories.CategoryService;
import com.erp.business.inventory.categories.dto.CategoryListResponse;
import com.erp.business.inventory.domain.TaxRate;
import com.erp.business.inventory.taxrate.TaxRateService;
import com.erp.business.inventory.unit.dto.UnitResponse;
import com.erp.business.inventory.unit.service.UnitService;
import com.erp.business.pos.restaurant.PosTableService;
import com.erp.business.pos.restaurant.domain.PosTable;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
import com.erp.platform.shared.event.StockAdjustmentPostedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
public class ErpEventsEndToEndIntegrationTest {

    private static final Long TENANT_ID = 1001L;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private CompanyFiscalYearRepository fiscalYearRepository;

    @Autowired
    private CompanyFinanceConfigRepository configRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JournalVoucherRepository voucherRepository;

    @Autowired
    private JournalVoucherLineRepository voucherLineRepository;

    @Autowired
    private UnitService unitService;

    @Autowired
    private TaxRateService taxRateService;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private PosTableService posTableService;

    private Company savedCompany;

    @BeforeEach
    void setupCompanyAndFiscalYear() {
        // Create an active Nepal PAN-only Restaurant Company
        Company company = Company.create(
                TENANT_ID,
                "E2E-REST-" + System.currentTimeMillis() % 100000,
                "Himalayan Taste Restaurant",
                "600123456",
                "Kathmandu",
                "014234567",
                "info@himalayantaste.com.np",
                CompanyType.PRIVATE_LIMITED,
                BusinessType.RESTAURANT,
                FiscalYearType.NEPALI_BS,
                false
        );
        savedCompany = companyRepository.save(company);

        Branch headOffice = Branch.create(TENANT_ID, savedCompany.getId(), "HO", "Head Office");
        headOffice.markAsHeadOffice();
        branchRepository.save(headOffice);

        // Seed Active Fiscal Year covering current date
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID,
                savedCompany.getId(),
                (short) 1,
                "2081/82",
                "081/82",
                "2081-04-01",
                "2082-03-31",
                LocalDate.now().minusMonths(6),
                LocalDate.now().plusMonths(6),
                FiscalYearType.NEPALI_BS
        );
        fy.activate();
        fiscalYearRepository.save(fy);
    }

    @Test
    @DisplayName("E2E Test 1: CompanyCreatedEvent triggers automated Chart of Accounts & Finance Config initialization")
    void testCompanyCreatedEvent_triggersCoaAndFinanceConfig() {
        Long companyId = savedCompany.getId();

        // Fire in-memory event across module boundaries
        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        // Verify Chart of Accounts was created for the company
        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(TENANT_ID, companyId);
        assertThat(accounts).isNotEmpty();

        // Verify standard Nepal Restaurant accounts exist
        assertThat(accountRepository.findByTenantIdAndCompanyIdAndCode(TENANT_ID, companyId, "1010")).isPresent(); // Cash in Hand
        assertThat(accountRepository.findByTenantIdAndCompanyIdAndCode(TENANT_ID, companyId, "4010")).isPresent(); // Food & Beverage Revenue
        assertThat(accountRepository.findByTenantIdAndCompanyIdAndCode(TENANT_ID, companyId, "5010")).isPresent(); // Kitchen Ingredients

        // Verify Finance Config is mapped and active
        Optional<CompanyFinanceConfig> configOpt = configRepository.findByTenantIdAndCompanyId(TENANT_ID, companyId);
        assertThat(configOpt).isPresent();
        CompanyFinanceConfig config = configOpt.get();
        assertThat(config.getDefaultCashAccount()).isNotNull();
        assertThat(config.getDefaultSalesAccount()).isNotNull();
        assertThat(config.getAutoPostPosSales()).isTrue();
        assertThat(config.getAutoPostSalesInvoices()).isTrue();
        assertThat(config.getAutoPostPurchaseInvoices()).isTrue();
    }

    @Test
    @DisplayName("E2E Test 2: Master data JIT self-healing auto-provisions Units, Tax Rates, Categories, and Tables")
    void testMasterDataJitSelfHealing() {
        Long companyId = savedCompany.getId();

        // 1. Units of Measure JIT
        List<UnitResponse> activeUnits = unitService.listActiveUnits(TENANT_ID, companyId);
        assertThat(activeUnits).isNotEmpty();
        assertThat(activeUnits).extracting(UnitResponse::code).contains("PCS", "KG", "LTR", "PORTION");

        // 2. Tax Rates JIT
        List<TaxRate> taxRates = taxRateService.list(TENANT_ID, companyId);
        assertThat(taxRates).isNotEmpty();
        assertThat(taxRates).extracting(TaxRate::getCode).contains("VAT13", "VAT0");

        // 3. Categories JIT
        List<CategoryListResponse> categories = categoryService.listActiveCategories(TENANT_ID, companyId);
        assertThat(categories).isNotEmpty();
        assertThat(categories).extracting(CategoryListResponse::slug).contains("general");

        // 4. POS Dining Tables JIT for Restaurant (company-wide owner scope during JIT check)
        com.erp.platform.common.tenancy.BranchContext.setScope(
                new com.erp.platform.common.tenancy.BranchContext.BranchScope(null, java.util.Set.of(), true));
        try {
            List<PosTable> tables = posTableService.listTables(TENANT_ID, companyId);
            assertThat(tables).isNotEmpty();
            assertThat(tables).extracting(PosTable::getTableNumber).contains("T-1", "T-2", "VIP-1");
        } finally {
            com.erp.platform.common.tenancy.BranchContext.clear();
        }
    }

    @Test
    @DisplayName("E2E Test 3: PosSaleCompletedEvent generates balanced General Ledger Journal Voucher")
    void testPosSaleCompletedEvent_createsBalancedVoucher() {
        Long companyId = savedCompany.getId();

        // Initialize COA first
        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        // Publish POS sale completed event (Cash tender: NPR 1,500.00)
        String receiptNumber = "POS-REC-" + System.currentTimeMillis();
        PosSaleCompletedEvent saleEvent = new PosSaleCompletedEvent(
                TENANT_ID,
                companyId,
                10L,
                receiptNumber,
                null,
                "Walk-in Customer",
                null,
                "CASH",
                new BigDecimal("1500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1500.00"),
                BigDecimal.ZERO,
                new BigDecimal("1500.00"),
                new BigDecimal("1500.00"),
                BigDecimal.ZERO,
                Instant.now(),
                "cashier-1",
                List.of(new PosSaleCompletedEvent.PosSaleItemLine(
                        101L, "MOMO", "Momo", new BigDecimal("5.00"), new BigDecimal("300.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1500.00")
                ))
        );

        eventPublisher.publishEvent(saleEvent);

        // Assert: General Ledger Journal Voucher was automatically generated
        Optional<JournalVoucher> voucherOpt = voucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        TENANT_ID, companyId, "POS", receiptNumber, JournalVoucherStatus.CANCELLED);

        assertThat(voucherOpt).isPresent();
        JournalVoucher voucher = voucherOpt.get();

        assertThat(voucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(voucher.getTotalDebit()).isEqualByComparingTo(new BigDecimal("1500.00"));
        assertThat(voucher.getTotalCredit()).isEqualByComparingTo(new BigDecimal("1500.00"));
        List<JournalVoucherLine> lines = voucherLineRepository
                .findByTenantIdAndCompanyIdAndJournalVoucherIdOrderByLineNumberAsc(
                        TENANT_ID, companyId, voucher.getId());
        assertThat(lines).hasSize(2); // Dr Cash, Cr Food Revenue
    }

    @Test
    @DisplayName("E2E Test 4: Event idempotency prevents duplicate vouchers on replay")
    void testEventIdempotency_preventsDuplicateVoucher() {
        Long companyId = savedCompany.getId();

        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        String receiptNumber = "POS-IDEMP-" + System.currentTimeMillis();
        PosSaleCompletedEvent saleEvent = new PosSaleCompletedEvent(
                TENANT_ID,
                companyId,
                11L,
                receiptNumber,
                null,
                null,
                null,
                "CASH",
                new BigDecimal("800.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("800.00"),
                BigDecimal.ZERO,
                new BigDecimal("800.00"),
                new BigDecimal("800.00"),
                BigDecimal.ZERO,
                Instant.now(),
                "cashier-1",
                List.of()
        );

        // Publish twice (simulating retry or replay)
        eventPublisher.publishEvent(saleEvent);
        eventPublisher.publishEvent(saleEvent);

        // Assert: Exactly 1 voucher was created
        long count = voucherRepository.findAll().stream()
                .filter(v -> "POS".equals(v.getSourceModule()) && receiptNumber.equals(v.getSourceReference()))
                .count();

        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("E2E Test 5: SalesInvoiceIssuedEvent generates balanced Dr. Receivable, Cr. Sales voucher")
    void testSalesInvoiceIssuedEvent_createsBalancedVoucher() {
        Long companyId = savedCompany.getId();

        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        String invoiceNumber = "INV-" + System.currentTimeMillis();
        SalesInvoiceIssuedEvent invoiceEvent = new SalesInvoiceIssuedEvent(
                TENANT_ID,
                companyId,
                1L,
                invoiceNumber,
                50L,
                "Corporate Client Pvt Ltd",
                "PAN-500123",
                LocalDate.now(),
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                new BigDecimal("4000.00"),
                "TAX_INVOICE",
                Instant.now(),
                "admin",
                List.of(new SalesInvoiceIssuedEvent.SalesInvoiceItemLine(
                        201L, "SRV-01", "Catering Services", new BigDecimal("1.00"), new BigDecimal("4000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("4000.00")
                ))
        );

        eventPublisher.publishEvent(invoiceEvent);

        Optional<JournalVoucher> voucherOpt = voucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        TENANT_ID, companyId, "SALES", invoiceNumber, JournalVoucherStatus.CANCELLED);

        assertThat(voucherOpt).isPresent();
        JournalVoucher voucher = voucherOpt.get();
        assertThat(voucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(voucher.getTotalDebit()).isEqualByComparingTo(new BigDecimal("4000.00"));
        assertThat(voucher.getTotalCredit()).isEqualByComparingTo(new BigDecimal("4000.00"));
    }

    @Test
    @DisplayName("E2E Test 6: PurchaseInvoicePostedEvent generates balanced Dr. Inventory, Cr. Payable voucher")
    void testPurchaseInvoicePostedEvent_createsBalancedVoucher() {
        Long companyId = savedCompany.getId();

        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        String billNumber = "BILL-" + System.currentTimeMillis();
        PurchaseInvoicePostedEvent purchaseEvent = new PurchaseInvoicePostedEvent(
                TENANT_ID,
                companyId,
                1L,
                billNumber,
                LocalDate.now(),
                70L,
                "SUP-001",
                "Organic Vegetables Supplier",
                "PAN-700123",
                new BigDecimal("3500.00"),
                BigDecimal.ZERO,
                new BigDecimal("3500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("3500.00"),
                new BigDecimal("3500.00"),
                "STANDARD",
                Instant.now(),
                "admin",
                List.of(new PurchaseInvoicePostedEvent.PurchaseInvoiceLineDetail(
                        301L, "POTATO", "Fresh Potatoes", new BigDecimal("50.00"), new BigDecimal("70.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("3500.00")
                ))
        );

        eventPublisher.publishEvent(purchaseEvent);

        Optional<JournalVoucher> voucherOpt = voucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        TENANT_ID, companyId, "PROCUREMENT", billNumber, JournalVoucherStatus.CANCELLED);

        assertThat(voucherOpt).isPresent();
        JournalVoucher voucher = voucherOpt.get();
        assertThat(voucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(voucher.getTotalDebit()).isEqualByComparingTo(new BigDecimal("3500.00"));
        assertThat(voucher.getTotalCredit()).isEqualByComparingTo(new BigDecimal("3500.00"));
    }

    @Test
    @DisplayName("E2E Test 7: StockAdjustmentPostedEvent generates balanced Dr. Shrinkage/Loss, Cr. Inventory voucher")
    void testStockAdjustmentPostedEvent_createsBalancedVoucher() {
        Long companyId = savedCompany.getId();

        eventPublisher.publishEvent(new CompanyCreatedEvent(
                TENANT_ID,
                companyId,
                savedCompany.getCompanyCode(),
                savedCompany.getCompanyName(),
                savedCompany.getPanNumber(),
                false,
                "RESTAURANT",
                1L
        ));

        String adjNumber = "ADJ-" + System.currentTimeMillis();
        StockAdjustmentPostedEvent adjEvent = new StockAdjustmentPostedEvent(
                TENANT_ID,
                companyId,
                1L,
                adjNumber,
                LocalDate.now(),
                1L,
                "Main Kitchen",
                "DECREASE",
                new BigDecimal("650.00"),
                "Spilled milk in storage",
                Instant.now(),
                "chef",
                List.of(new StockAdjustmentPostedEvent.StockAdjustmentLineDetail(
                        401L, "MILK", "Whole Milk", "DECREASE", new BigDecimal("10.00"), new BigDecimal("65.00"), new BigDecimal("650.00")
                ))
        );

        eventPublisher.publishEvent(adjEvent);

        Optional<JournalVoucher> voucherOpt = voucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        TENANT_ID, companyId, "INVENTORY", adjNumber, JournalVoucherStatus.CANCELLED);

        assertThat(voucherOpt).isPresent();
        JournalVoucher voucher = voucherOpt.get();
        assertThat(voucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(voucher.getTotalDebit()).isEqualByComparingTo(new BigDecimal("650.00"));
        assertThat(voucher.getTotalCredit()).isEqualByComparingTo(new BigDecimal("650.00"));
    }
}
