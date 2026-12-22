package com.erp.platform.monolith;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.listener.FinanceEventListener;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.recipe.SaveRecipeRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.domain.Action;
import com.erp.platform.identity.domain.ActionEntity;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.DataScope;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.Permission;
import com.erp.platform.identity.domain.ResourceMaster;
import com.erp.platform.identity.domain.ResourceStatus;
import com.erp.platform.identity.domain.Role;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.UserRole;
import com.erp.platform.identity.infrastructure.persistence.ActionRepository;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.PermissionRepository;
import com.erp.platform.identity.infrastructure.persistence.ResourceMasterRepository;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.identity.interfaces.rest.filter.FiscalYearFilter;
import com.erp.platform.shared.event.PosRecipeCogsPostedEvent;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end monolith verification of:
 * 1. Trial Balance, P&amp;L, Balance Sheet (Assets == Liabilities + Equity), and Cash Flow
 *    branch-level isolation (HO vs Consolidated vs JNK 0.00 + 403 on includeAllBranches=true).
 * 2. Automatic POS recipe ingredient consumption GL voucher posting (Dr COGS 5010 / Cr Inventory 1040)
 *    with idempotent replay protection.
 */
@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class FinancialStatementsAndPosCogsIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;

    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyService companyService;
    @Autowired private BranchService branchService;
    @Autowired private BranchRepository branchRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserBranchRepository userBranchRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ResourceMasterRepository resourceMasterRepository;
    @Autowired private ActionRepository actionRepository;
    @Autowired private PermissionRepository permissionRepository;

    @Autowired private ChartOfAccountsService chartOfAccountsService;
    @Autowired private CompanyFinanceConfigRepository financeConfigRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private JournalVoucherRepository journalVoucherRepository;
    @Autowired private FinanceEventListener financeEventListener;

    @Autowired private UnitRepository unitRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private StockMovementService stockMovementService;
    @Autowired private RecipePort recipePort;
    @Autowired private PosRegisterRepository posRegisterRepository;
    @Autowired private PosSessionRepository posSessionRepository;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Financial statements enforce HO/Consolidated/JNK isolation and POS recipe checkout auto-posts idempotent COGS JV")
    void financialStatementsAndPosRecipeCogsWorkEndToEndWithBranchIsolation() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "FIN-" + suffix,
                "Himalayan Bistro Co",
                "Himalayan Bistro Co",
                "fin-" + suffix + "@erp.local",
                "9800000300",
                "https://bistro.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-" + suffix, "owner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 500000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Bistro " + suffix,
                        pan,
                        "Kathmandu",
                        "014111111",
                        "co-fin-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RESTAURANT,
                        FiscalYearType.NEPALI_BS,
                        false,
                        pan,
                        null,
                        null,
                        "Thamel",
                        "26",
                        "Marg",
                        null,
                        null,
                        null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();

        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));

        CompanyFiscalYear fy = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .stream()
                .filter(CompanyFiscalYear::isActive)
                .findFirst()
                .orElseThrow();

        // Seed Chart of Accounts + Finance Config
        chartOfAccountsService.seedCoa(tenantId, companyId, null, "system");
        CompanyFinanceConfig finConfig = financeConfigRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseThrow();
        assertThat(finConfig.getDefaultCogsAccount()).isNotNull();
        assertThat(finConfig.getDefaultInventoryAccount()).isNotNull();

        Account inventoryAcc = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1040")
                .orElseThrow();
        Account equityAcc = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "3010")
                .orElseGet(() -> accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId).stream()
                        .filter(a -> "EQUITY".equals(a.getRootType().name()))
                        .findFirst()
                        .orElseThrow());

        LocalDate today = LocalDate.now();
        LocalDate txDate = (today.isBefore(fy.getStartDateAd()) || today.isAfter(fy.getEndDateAd()))
                ? fy.getStartDateAd().plusDays(1)
                : today;

        // Post opening capital / inventory voucher strictly in Head Office (HO): Dr Inventory 1,000 / Cr Equity 1,000
        JournalVoucher openingJv = JournalVoucher.createDraft(
                tenantId, companyId, "JV-OPEN-" + suffix,
                JournalVoucherType.JOURNAL, txDate, fy.getId(), hoBranch.getId(),
                "HO opening inventory capitalization", "MANUAL", "OPEN-" + suffix);
        openingJv.addLine(JournalVoucherLine.ofDebit(1, inventoryAcc, new BigDecimal("1000.00"),
                SubledgerType.NONE, null, null, "Initial stock asset", null));
        openingJv.addLine(JournalVoucherLine.ofCredit(2, equityAcc, new BigDecimal("1000.00"),
                SubledgerType.NONE, null, null, "Initial capital", null));
        openingJv.post("system");
        journalVoucherRepository.save(openingJv);

        // Seed ingredient Flour (10 KG @ Rs 100/KG = Rs 1,000) and manufactured dish Momo (0.5 KG Flour -> Rs 50 COGS, Price Rs 300)
        Unit kg = unitRepository.save(Unit.create(
                tenantId, companyId, "Kilogram", "KG", UnitDimension.MASS, "kg", 3, null, null, true));
        Unit plate = unitRepository.save(Unit.create(
                tenantId, companyId, "Plate", "PLATE", UnitDimension.COUNT, "plate", 0, null, null, false));

        Item flour = itemRepository.save(Item.create(
                tenantId, companyId, "RAW-FLR-" + suffix, "Flour", kg, BigDecimal.ZERO,
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("100.00")).isComponent(true).build()));
        Item momo = itemRepository.save(Item.create(
                tenantId, companyId, "DISH-MOMO-" + suffix, "Veg Momo", plate, new BigDecimal("300.00"),
                Item.ItemChanges.builder().isManufactured(true).isInventoryTracked(true).build()));

        recipePort.saveRecipe(tenantId, companyId, new SaveRecipeRequest(
                momo.getId(),
                "REC-MOMO-" + suffix,
                "Veg Momo Recipe",
                BigDecimal.ONE,
                plate.getId(),
                null,
                List.of(new SaveRecipeRequest.Line(flour.getId(), new BigDecimal("0.500"), kg.getId(), BigDecimal.ZERO, 1, null))),
                "owner");

        JwtAuthenticatedUser adminPrincipal = new JwtAuthenticatedUser(
                adminUser.getId().toString(), adminUser.getUsername(), adminUser.getEmail(),
                "Owner Admin", tenantId, List.of("TENANT_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                adminPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setFiscalYearId(fy.getId().toString());
        RequestContext.setUserId(adminUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(hoBranch.getId(), Set.of(hoBranch.getId()), true));

        stockMovementService.postReceipt(tenantId, companyId, new StockReceiptRequest(
                "OPENING_STOCK", 9001L, "OPN-FIN-" + suffix, Instant.now(), "owner", "Opening Flour",
                List.of(new StockMovementLineRequest(
                        whMain.getId(), flour.getId(), "KG",
                        new BigDecimal("10.000"), new BigDecimal("100.00"), null, null)),
                hoBranch.getId(), fy.getId()));

        PosRegister register = PosRegister.create(
                "REG-FIN-" + suffix, "HO Counter",
                whMain.getId(), whMain.getCode(), whMain.getName(),
                hoBranch.getId(), hoBranch.getBranchName(), null);
        register.assignScope(tenantId, companyId);
        register = posRegisterRepository.save(register);

        PosSession session = PosSession.open(
                "SES-FIN-" + suffix,
                register.getId(), register.getRegisterCode(), register.getRegisterName(),
                adminUser.getId().toString(), "Owner Admin",
                BigDecimal.ZERO, fy.getId(), "Shift");
        session.assignScope(tenantId, companyId);
        session.assignBranch(hoBranch.getId());
        session = posSessionRepository.save(session);

        // Create branch-restricted JNK user (RY)
        Role jnkRole = ensureFinanceReportRole(tenantId, "JNK_FIN_" + suffix);
        User ryUser = User.create(
                tenantId, "ry-fin-" + suffix, "ry-fin-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "RY", "Janakpur", null, null, null, jnkBranch.id(), null);
        ryUser.activate(Instant.now());
        ryUser = userRepository.save(ryUser);
        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), ryUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));
        userRoleRepository.save(UserRole.assign(
                ryUser.getId(), jnkRole.getId(), tenantId, "system", Instant.now(), null, true));

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("FINANCE_REPORT", "POS_TRANSACTION_CHECKOUT", "POS_TRANSACTION_VIEW"));
        String ryToken = jwtService.generateAccessToken(
                ryUser.getId().toString(), tenantId, ryUser.getUsername(),
                ryUser.getEmail(), "RY Janakpur",
                List.of(jnkRole.getRoleCode()),
                List.of("FINANCE_REPORT"));

        // 1. Checkout 1x Veg Momo in HO via HTTP -> deducts 0.5 KG Flour (Rs 50) & auto-posts POS sale (Rs 300) + COGS JV (Rs 50)
        String checkoutBody = """
                {
                  "sessionId": %d,
                  "lines": [
                    { "itemId": %d, "quantity": 1, "discountPercentage": 0 }
                  ],
                  "paymentMethod": "CASH",
                  "amountTendered": 300.00
                }
                """.formatted(session.getId(), momo.getId());

        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/pos/transactions")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode checkoutJson = objectMapper.readTree(checkoutRes.getResponse().getContentAsString());
        long txId = checkoutJson.get("id").asLong();
        String txNumber = checkoutJson.get("transactionNumber").asText();

        // Verify balanced Recipe COGS JV posted with companyId, fiscalYearId, and branchId = HO
        JournalVoucher cogsVoucher = journalVoucherRepository
                .findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                        tenantId, companyId, "POS_RECIPE_COGS", txNumber + "-RECIPE-COGS", JournalVoucherStatus.CANCELLED)
                .orElseThrow();
        assertThat(cogsVoucher.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(cogsVoucher.getFiscalYearId()).isEqualTo(fy.getId());
        assertThat(cogsVoucher.getTotalDebit()).isEqualByComparingTo("50.00");
        assertThat(cogsVoucher.getTotalCredit()).isEqualByComparingTo("50.00");

        // 2. Replay PosRecipeCogsPostedEvent (simulating outbox retry) and assert no duplicate COGS JV is created
        financeEventListener.onPosRecipeCogsPosted(new PosRecipeCogsPostedEvent(
                tenantId, companyId, hoBranch.getId(), fy.getId(),
                txId, txNumber, today, new BigDecimal("50.00")));
        long cogsCount = journalVoucherRepository.findAll().stream()
                .filter(v -> tenantId.equals(v.getTenantId())
                        && companyId.equals(v.getCompanyId())
                        && "POS_RECIPE_COGS".equals(v.getSourceModule())
                        && (txNumber + "-RECIPE-COGS").equals(v.getSourceReference()))
                .count();
        assertThat(cogsCount).isEqualTo(1L);

        // 3. Verify all 4 Financial Statements for Head Office (HO)
        String reportEnd = fy.getEndDateAd().toString();
        String reportStart = fy.getStartDateAd().toString();

        mockMvc.perform(get("/api/v1/finance/reports/trial-balance")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("asOfDate", reportEnd)
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBalanced").value(true))
                .andExpect(jsonPath("$.totalDebit").value(1300.0))
                .andExpect(jsonPath("$.totalCredit").value(1300.0));

        mockMvc.perform(get("/api/v1/finance/reports/profit-loss")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("fromDate", reportStart)
                        .param("toDate", reportEnd)
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRevenue").value(300.0))
                .andExpect(jsonPath("$.totalCogs").value(50.0))
                .andExpect(jsonPath("$.grossProfit").value(250.0))
                .andExpect(jsonPath("$.netProfitOrLoss").value(250.0));

        mockMvc.perform(get("/api/v1/finance/reports/balance-sheet")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("asOfDate", reportEnd)
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBalanced").value(true))
                .andExpect(jsonPath("$.totalAssets").value(1250.0))
                .andExpect(jsonPath("$.currentPeriodProfit").value(250.0))
                .andExpect(jsonPath("$.totalLiabilitiesAndEquity").value(1250.0));

        mockMvc.perform(get("/api/v1/finance/reports/cash-flow")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("fromDate", reportStart)
                        .param("toDate", reportEnd)
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isReconciled").value(true))
                .andExpect(jsonPath("$.netOperatingCashFlow").value(300.0))
                .andExpect(jsonPath("$.netCashFlow").value(300.0))
                .andExpect(jsonPath("$.closingCashBalance").value(300.0));

        // 4. Verify Consolidated (includeAllBranches=true) for admin returns company-wide balanced totals
        mockMvc.perform(get("/api/v1/finance/reports/balance-sheet")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("asOfDate", reportEnd)
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBalanced").value(true))
                .andExpect(jsonPath("$.totalAssets").value(1250.0))
                .andExpect(jsonPath("$.totalLiabilitiesAndEquity").value(1250.0));

        // 5. Verify Janakpur Branch (JNK) user sees 0.00 across all 4 statements & gets 403 on includeAllBranches=true
        mockMvc.perform(get("/api/v1/finance/reports/trial-balance")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("asOfDate", reportEnd)
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBalanced").value(true))
                .andExpect(jsonPath("$.totalDebit").value(0.0))
                .andExpect(jsonPath("$.totalCredit").value(0.0))
                .andExpect(jsonPath("$.lines.length()").value(0));

        mockMvc.perform(get("/api/v1/finance/reports/profit-loss")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("fromDate", reportStart)
                        .param("toDate", reportEnd)
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRevenue").value(0.0))
                .andExpect(jsonPath("$.totalCogs").value(0.0))
                .andExpect(jsonPath("$.netProfitOrLoss").value(0.0));

        mockMvc.perform(get("/api/v1/finance/reports/balance-sheet")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("asOfDate", reportEnd)
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBalanced").value(true))
                .andExpect(jsonPath("$.totalAssets").value(0.0))
                .andExpect(jsonPath("$.totalLiabilitiesAndEquity").value(0.0));

        mockMvc.perform(get("/api/v1/finance/reports/cash-flow")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fy.getId().toString())
                        .param("fromDate", reportStart)
                        .param("toDate", reportEnd)
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isReconciled").value(true))
                .andExpect(jsonPath("$.netCashFlow").value(0.0))
                .andExpect(jsonPath("$.closingCashBalance").value(0.0));

        for (String path : List.of("/trial-balance", "/profit-loss", "/balance-sheet", "/cash-flow")) {
            mockMvc.perform(get("/api/v1/finance/reports" + path)
                            .param("companyId", companyId.toString())
                            .param("fiscalYearId", fy.getId().toString())
                            .param("includeAllBranches", "true")
                            .header("Authorization", "Bearer " + ryToken)
                            .header("X-Company-Id", companyId.toString())
                            .header("X-Fiscal-Year-Id", fy.getId().toString())
                            .header("X-Branch-Id", jnkBranch.id().toString()))
                    .andExpect(status().isForbidden());
        }
    }

    private Role ensureFinanceReportRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ResourceMaster finRes = resourceMasterRepository.findByResourceCode("FINANCE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "FINANCE", "Finance", "FINANCE", "Finance", ResourceStatus.ACTIVE, true)));
        Permission finReport = permissionRepository.findByPermissionCode("FINANCE_REPORT")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, finRes, viewAction, "View Financial Reports", "View financial reports")));
        Role role = Role.createCustom(tenantId, roleCode, "Branch Accountant", "Branch-scoped accountant");
        role.assignPermission(finReport, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
