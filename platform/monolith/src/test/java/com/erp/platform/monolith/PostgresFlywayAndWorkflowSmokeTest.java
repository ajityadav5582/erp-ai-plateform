package com.erp.platform.monolith;

import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockBalance;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.identity.domain.Action;
import com.erp.platform.identity.domain.ActionEntity;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.DataScope;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.Permission;
import com.erp.platform.identity.domain.ResourceMaster;
import com.erp.platform.identity.domain.Role;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.UserRole;
import com.erp.platform.identity.infrastructure.persistence.ActionRepository;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.identity.infrastructure.persistence.PermissionRepository;
import com.erp.platform.identity.infrastructure.persistence.ResourceMasterRepository;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
import com.erp.platform.shared.event.SalesReturnPostedEvent;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL 16 + Flyway end-to-end monolith smoke suite covering schema
 * validation, procurement/sales/POS stock & GL voucher chains, return reversals,
 * and HTTP multi-tenant / multi-branch 403 isolation.
 */
@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresFlywayAndWorkflowSmokeTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("erpai_platform")
            .withUsername("erpai")
            .withPassword("erpai_dev_password");

    @DynamicPropertySource
    static void configurePostgresAndRunFlyway(DynamicPropertyRegistry registry) {
        Path flywayRoot = resolveFlywayRoot();
        migrateTree(flywayRoot.resolve("identity"), "identity_flyway_schema_history");
        migrateTree(flywayRoot.resolve("platform"), "flyway_schema_history");
        migrateTree(flywayRoot.resolve("inventory"), "inventory_flyway_schema_history");

        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.generate-ddl", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.flyway.enabled", () -> "false");
    }

    private static void migrateTree(Path location, String historyTable) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + location.toAbsolutePath())
                .table(historyTable)
                .baselineVersion("0")
                .baselineOnMigrate(true)
                .validateMigrationNaming(true)
                .load()
                .migrate();
    }

    private static Path resolveFlywayRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("infrastructure/postgres/flyway");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not locate infrastructure/postgres/flyway from " + Path.of("").toAbsolutePath());
    }

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserBranchRepository userBranchRepository;
    @Autowired private ActionRepository actionRepository;
    @Autowired private ResourceMasterRepository resourceMasterRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private UnitRepository unitRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private StockBalanceRepository stockBalanceRepository;
    @Autowired private StockMovementService stockMovementService;
    @Autowired private JournalVoucherRepository voucherRepository;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private JwtService jwtService;
    @Autowired private BranchFilter branchFilter;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("prevent_sales_invoice_mutation trigger allows batch/expiry/free_qty updates on issued invoice lines (V130)")
    void issuedSalesInvoiceLineTrackingUpdatePassesMutationTrigger() {
        // V130 fix: the line trigger previously referenced a non-existent vat_amount column,
        // so issuing a draft invoice (which updates batch_number / expiry_date / free_qty on
        // sales_invoice_lines) failed with 'record "new" has no field "vat_amount"'.
        String suffix = String.valueOf((System.nanoTime() + 13) % 1_000_000L);

        Long invoiceId = jdbcTemplate.queryForObject("""
                INSERT INTO sales_invoices
                    (tenant_id, company_id, invoice_number, customer_code, customer_name,
                     invoice_date, invoice_date_np, status, invoice_type,
                     subtotal_amount, taxable_amount, vat_amount, total_amount, balance_amount)
                VALUES (?, ?, ?, 'WALK-IN', 'Cash Customer',
                        CURRENT_DATE, '2082-04-01', 'ISSUED', 'TAX_INVOICE',
                        1000, 1000, 130, 1130, 1130)
                RETURNING id
                """,
                Long.class, 990001L, 990002L, "SI-V130-" + suffix);

        Long lineId = jdbcTemplate.queryForObject("""
                INSERT INTO sales_invoice_lines
                    (tenant_id, company_id, sales_invoice_id, line_number, item_id, item_code, item_name,
                     uom_code, quantity, unit_price, discount_percentage, vat_type, vat_rate, line_amount,
                     excise_amount, free_qty)
                VALUES (?, ?, ?, 1, 1, 'SKU-V130', 'Trigger Probe Item',
                        'PCS', 10, 100, 0, 'TAXABLE', 13, 1000,
                        0, 2)
                RETURNING id
                """,
                Long.class, 990001L, 990002L, invoiceId);

        // The issue path stamps batch/expiry/serial metadata on lines of an issued invoice.
        int updated = jdbcTemplate.update("""
                UPDATE sales_invoice_lines
                SET batch_number = ?, expiry_date = DATE '2027-06-30', serial_number = ?, free_qty = 2
                WHERE id = ?
                """, "BATCH-V130", "SN-V130", lineId);

        assertThat(updated).isEqualTo(1);

        // Immutability is still enforced: an economically relevant column may not change.
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE sales_invoice_lines SET vat_rate = 15 WHERE id = ?", lineId))
                .hasMessageContaining("Nepal IRD Compliance Violation");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE sales_invoice_lines SET free_qty = 3 WHERE id = ?", lineId))
                .hasMessageContaining("Nepal IRD Compliance Violation");
    }

    @Test
    @DisplayName("All three Flyway trees (identity, platform, inventory) migrate cleanly on PostgreSQL 16")
    void allThreeFlywayTreesApplyCleanlyOnPostgres() {
        Integer identityCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM identity_flyway_schema_history WHERE success = true", Integer.class);
        Integer platformCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = true", Integer.class);
        Integer inventoryCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM inventory_flyway_schema_history WHERE success = true", Integer.class);

        assertThat(identityCount).isPositive();
        assertThat(platformCount).isPositive();
        assertThat(inventoryCount).isPositive();
    }

    @Test
    @DisplayName("PostgreSQL E2E: Procurement receipt + bill and POS/Sales issue + return reversal")
    void procurementSalesPosStockAndReturnReversalWorkOnPostgres() {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = Tenant.create(
                "PG-" + suffix,
                "PG Smoke Tenant",
                "PG Smoke Tenant",
                "smoke-" + suffix + "@erp.local",
                "9800000000",
                null,
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA);
        tenant = tenantRepository.save(tenant);
        Long tenantId = tenant.getId();

        Company company = Company.create(
                tenantId,
                "PGCO-" + suffix,
                "Himalayan Retail Pvt Ltd",
                "600987654",
                "Kathmandu",
                "014000000",
                "co-" + suffix + "@erp.local",
                CompanyType.PRIVATE_LIMITED,
                BusinessType.GENERAL_RETAIL,
                FiscalYearType.NEPALI_BS,
                true);
        company = companyRepository.save(company);
        Long companyId = company.getId();

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "2082/83", "082/83", "2082-04-01", "2083-03-31",
                LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(9),
                FiscalYearType.NEPALI_BS);
        fy.activate();
        fy = fiscalYearRepository.save(fy);

        Branch branchOne = Branch.create(tenantId, companyId, "KTM1", "Kathmandu Branch 1");
        branchOne = branchRepository.save(branchOne);

        Branch branchTwo = Branch.create(tenantId, companyId, "PKR2", "Pokhara Branch 2");
        branchTwo = branchRepository.save(branchTwo);

        User branchUser = User.create(
                tenantId, "branchuser-" + suffix, "branchuser-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Branch", "User", null, null, null, branchOne.getId(), null);
        branchUser.activate(Instant.now());
        branchUser = userRepository.save(branchUser);

        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), branchUser.getId(), branchOne.getId(),
                tenantId, companyId, "system", Instant.now(), true));

        eventPublisher.publishEvent(new CompanyCreatedEvent(
                tenantId, companyId, company.getCompanyCode(), company.getCompanyName(),
                company.getPanNumber(), true, "GENERAL_RETAIL", 1L));

        Unit unit = unitRepository.save(Unit.create(tenantId, companyId, "Piece", "PCS", UnitDimension.COUNT, "pc", 0, null, null, false));

        Warehouse warehouse = warehouseRepository.save(
                Warehouse.create(tenantId, companyId, "WH-" + suffix, "KTM Main Warehouse",
                        WarehouseType.GENERAL, branchOne.getId(), "Kathmandu", "014000001"));

        Item item = Item.create(
                tenantId,
                companyId,
                "SKU-" + suffix,
                "Basmati Rice 5KG",
                unit,
                new BigDecimal("650.00"),
                null);
        item = itemRepository.save(item);

        // Bind authenticated user, tenant, company, and branch context for BranchScopeGuard + PostgreSQL user_branches
        JwtAuthenticatedUser principal = new JwtAuthenticatedUser(
                branchUser.getId().toString(), branchUser.getUsername(), branchUser.getEmail(),
                "Branch User", tenantId, List.of("MANAGER"), List.of("PURCHASE_ORDER_VIEW"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_MANAGER"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(branchUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(branchOne.getId(), Set.of(branchOne.getId()), false));

        // 1. Procurement: Goods Receipt stock post + Purchase Invoice (VAT + TDS) -> balanced GL voucher
        stockMovementService.postReceipt(tenantId, companyId, new StockReceiptRequest(
                "GOODS_RECEIPT", 9001L, "GRN-PG-" + suffix, Instant.now(), "1", "Initial receipt",
                List.of(new StockMovementLineRequest(warehouse.getId(), item.getId(), "PCS",
                        new BigDecimal("10.00"), new BigDecimal("500.00"), null, null)),
                branchOne.getId()));

        StockBalance afterReceipt = stockBalanceRepository
                .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                        tenantId, companyId, warehouse.getId(), item.getId(), unit.getId())
                .orElseThrow();
        assertThat(afterReceipt.getOnHandQty()).isEqualByComparingTo(new BigDecimal("10.00"));

        String billNo = "BILL-PG-" + suffix;
        eventPublisher.publishEvent(new PurchaseInvoicePostedEvent(
                tenantId, companyId, branchOne.getId(), 9002L, billNo, LocalDate.now(),
                70L, "SUP-01", "Nepal Agro Traders", "300112233",
                new BigDecimal("5000.00"), new BigDecimal("5000.00"), BigDecimal.ZERO,
                new BigDecimal("650.00"), new BigDecimal("75.00"), new BigDecimal("5575.00"), new BigDecimal("5650.00"),
                "STANDARD", Instant.now(), "1",
                List.of(new PurchaseInvoicePostedEvent.PurchaseInvoiceLineDetail(
                        item.getId(), item.getSku(), item.getNameEn(),
                        new BigDecimal("10.00"), new BigDecimal("500.00"), new BigDecimal("650.00"), BigDecimal.ZERO, new BigDecimal("5000.00")))));

        JournalVoucher purchaseVoucher = voucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        tenantId, companyId, "PROCUREMENT", billNo, JournalVoucherStatus.CANCELLED)
                .orElseThrow();
        assertThat(purchaseVoucher.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(purchaseVoucher.getTotalDebit()).isEqualByComparingTo(purchaseVoucher.getTotalCredit());

        // 2. Sales & POS: Issue 4 units + POS Sale / Sales Invoice + Sales Return Reversal
        stockMovementService.postIssue(tenantId, companyId, new StockReceiptRequest(
                "POS_TRANSACTION", 9003L, "POS-PG-" + suffix, Instant.now(), "1", "POS sale",
                List.of(new StockMovementLineRequest(warehouse.getId(), item.getId(), "PCS", new BigDecimal("4.00"))),
                branchOne.getId()));

        StockBalance afterIssue = stockBalanceRepository
                .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                        tenantId, companyId, warehouse.getId(), item.getId(), unit.getId())
                .orElseThrow();
        assertThat(afterIssue.getOnHandQty()).isEqualByComparingTo(new BigDecimal("6.00"));

        String posInv = "POS-PG-" + suffix;
        eventPublisher.publishEvent(new PosSaleCompletedEvent(
                tenantId, companyId, branchOne.getId(), 9003L, posInv, null, "Walk-in", null,
                "CASH", new BigDecimal("2600.00"), BigDecimal.ZERO, new BigDecimal("2600.00"), BigDecimal.ZERO,
                new BigDecimal("338.00"), new BigDecimal("2938.00"), new BigDecimal("3000.00"), new BigDecimal("62.00"),
                new BigDecimal("2938.00"), BigDecimal.ZERO, Instant.now(), "1", List.of()));
        assertThat(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "POS", posInv, JournalVoucherStatus.CANCELLED)).isPresent();

        String salesInv = "SI-PG-" + suffix;
        eventPublisher.publishEvent(new SalesInvoiceIssuedEvent(
                tenantId, companyId, branchOne.getId(), 9004L, salesInv, 55L, "B2B Buyer", "600555444",
                LocalDate.now(), new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("130.00"), new BigDecimal("1130.00"),
                "TAX_INVOICE", Instant.now(), "1", List.of()));
        assertThat(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "SALES", salesInv, JournalVoucherStatus.CANCELLED)).isPresent();

        // Return Reversal: restore stock + post Credit Note reversal voucher
        stockMovementService.reverseIssue(tenantId, companyId, new StockReceiptRequest(
                "POS_TRANSACTION", 9003L, "RET-PG-" + suffix, Instant.now(), "1", "Return reversal",
                List.of(new StockMovementLineRequest(warehouse.getId(), item.getId(), "PCS", new BigDecimal("4.00"))),
                branchOne.getId()));

        StockBalance afterReversal = stockBalanceRepository
                .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                        tenantId, companyId, warehouse.getId(), item.getId(), unit.getId())
                .orElseThrow();
        assertThat(afterReversal.getOnHandQty()).isEqualByComparingTo(new BigDecimal("10.00"));

        String creditNote = "CN-PG-" + suffix;
        eventPublisher.publishEvent(new SalesReturnPostedEvent(
                tenantId, companyId, branchOne.getId(), 9005L, creditNote, 9004L, salesInv, LocalDate.now(),
                55L, "CUST-55", "B2B Buyer", new BigDecimal("1000.00"), BigDecimal.ZERO,
                new BigDecimal("130.00"), new BigDecimal("1130.00"), "Damaged goods", Instant.now(), "1"));
        assertThat(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "SALES", creditNote, JournalVoucherStatus.CANCELLED)).isPresent();
    }

    @Test
    @DisplayName("PostgreSQL HTTP E2E: Multi-branch allowed 200 / unauthorized 403 and cross-tenant 403 isolation")
    void httpBranchAndTenantIsolationEnforces403OnPostgres() throws Exception {
        String suffix = String.valueOf((System.nanoTime() + 7) % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "PGH-" + suffix,
                "PG HTTP Tenant",
                "PG HTTP Tenant",
                "http-" + suffix + "@erp.local",
                "9800000001",
                null,
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        Company company = companyRepository.save(Company.create(
                tenantId,
                "PGHC-" + suffix,
                "Everest Supply Pvt Ltd",
                "600987655",
                "Kathmandu",
                "014000002",
                "hco-" + suffix + "@erp.local",
                CompanyType.PRIVATE_LIMITED,
                BusinessType.GENERAL_RETAIL,
                FiscalYearType.NEPALI_BS,
                true));
        Long companyId = company.getId();

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1,
                "2082/83", "082/83", "2082-04-01", "2083-03-31",
                LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(9),
                FiscalYearType.NEPALI_BS);
        fy.activate();
        fy = fiscalYearRepository.save(fy);

        Branch branchOne = branchRepository.save(Branch.create(tenantId, companyId, "KTM1", "Kathmandu Branch 1"));
        Branch branchTwo = branchRepository.save(Branch.create(tenantId, companyId, "PKR2", "Pokhara Branch 2"));

        User branchUser = User.create(
                tenantId, "httpuser-" + suffix, "httpuser-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Branch", "User", null, null, null, branchOne.getId(), null);
        branchUser.activate(Instant.now());
        branchUser = userRepository.save(branchUser);

        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), branchUser.getId(), branchOne.getId(),
                tenantId, companyId, "system", Instant.now(), true));

        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ResourceMaster poResource = resourceMasterRepository.findByResourceCode("PURCHASE_ORDER")
                .orElseThrow();
        Permission poViewPermission = permissionRepository.findByPermissionCode("PURCHASE_ORDER_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, poResource, viewAction, "View Purchase Orders", "View purchase orders")));

        Role managerRole = Role.createCustom(tenantId, "MANAGER", "Branch Manager", "Branch-scoped procurement manager");
        managerRole.assignPermission(poViewPermission, DataScope.ALL, "system");
        managerRole = roleRepository.save(managerRole);

        userRoleRepository.save(UserRole.assign(
                branchUser.getId(), managerRole.getId(), tenantId, "system", Instant.now(), null, true));

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .addFilters(branchFilter)
                .build();

        String branchToken = jwtService.generateAccessToken(
                branchUser.getId().toString(), tenantId, branchUser.getUsername(),
                branchUser.getEmail(), "Branch User", List.of("MANAGER"), List.of("PURCHASE_ORDER_VIEW"));

        // Selecting authorized Branch 1 -> succeeds with 200 OK
        mockMvc.perform(get("/api/v1/procurement/purchase-orders")
                        .header("Authorization", "Bearer " + branchToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", branchOne.getId().toString()))
                .andExpect(status().isOk());

        // Selecting unauthorized Branch 2 -> rejected by BranchFilter with 403 BRANCH_ACCESS_DENIED
        mockMvc.perform(get("/api/v1/procurement/purchase-orders")
                        .header("Authorization", "Bearer " + branchToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", branchTwo.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("BRANCH_ACCESS_DENIED"));

        // Cross-tenant query on integration endpoint -> rejected with 403
        String adminToken = jwtService.generateAccessToken(
                branchUser.getId().toString(), tenantId, branchUser.getUsername(),
                branchUser.getEmail(), "Tenant Admin", List.of("TENANT_ADMIN"), List.of());

        mockMvc.perform(get("/api/v1/ird/company-config")
                        .param("tenantId", String.valueOf(tenantId + 999L))
                        .param("companyId", companyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
