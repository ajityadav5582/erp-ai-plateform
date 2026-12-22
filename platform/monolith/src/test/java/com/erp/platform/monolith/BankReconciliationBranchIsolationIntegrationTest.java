package com.erp.platform.monolith;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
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
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end HTTP + JPA integration test enforcing strict branch-level isolation
 * on Bank Reconciliation (/api/v1/finance/reconciliation).
 */
@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class BankReconciliationBranchIsolationIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JwtService jwtService;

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
    @Autowired private AccountRepository accountRepository;
    @Autowired private JournalVoucherRepository journalVoucherRepository;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("RY on JNK only sees POS-2083-84-000013 (NPR 1,000.00), gets 403 on includeAllBranches=true and cross-branch clear")
    void bankReconciliationEnforcesStrictBranchIsolation() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "REC-" + suffix,
                "AK Restaurant Group",
                "AK Restaurant Group",
                "rec-" + suffix + "@erp.local",
                "9800000400",
                "https://akrec.erp.local",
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

        String pan = String.format("%09d", 400000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        pan,
                        "Kathmandu",
                        "014111111",
                        "co-rec-" + suffix + "@erp.local",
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
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));

        CompanyFiscalYear fy = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .stream()
                .filter(CompanyFiscalYear::isActive)
                .findFirst()
                .orElseThrow();

        chartOfAccountsService.seedCoa(tenantId, companyId, null, "system");
        Account bankOrCashAcc = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId).stream()
                .filter(a -> Boolean.TRUE.equals(a.getIsBankOrCash()))
                .findFirst()
                .orElseThrow();
        Account salesAcc = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "4010")
                .orElseGet(() -> accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId).stream()
                        .filter(a -> "REVENUE".equals(a.getRootType().name()))
                        .findFirst()
                        .orElseThrow());

        LocalDate txDate = LocalDate.now();
        if (txDate.isBefore(fy.getStartDateAd()) || txDate.isAfter(fy.getEndDateAd())) {
            txDate = fy.getStartDateAd().plusDays(1);
        }

        // HO deposit: NPR 5,000.00
        JournalVoucher hoVoucher = JournalVoucher.createDraft(
                tenantId, companyId, "POS-2083-84-000011",
                JournalVoucherType.RECEIPT, txDate, fy.getId(), hoBranch.getId(),
                "HO POS Cash Sale", "POS", "POS-2083-84-000011");
        JournalVoucherLine hoBankLine = JournalVoucherLine.ofDebit(
                1, bankOrCashAcc, new BigDecimal("5000.00"),
                SubledgerType.NONE, null, null, "HO Deposit", "POS-2083-84-000011");
        hoVoucher.addLine(hoBankLine);
        hoVoucher.addLine(JournalVoucherLine.ofCredit(
                2, salesAcc, new BigDecimal("5000.00"),
                SubledgerType.NONE, null, null, "HO Sales", "POS-2083-84-000011"));
        hoVoucher.post("system");
        hoVoucher = journalVoucherRepository.save(hoVoucher);
        Long hoLineId = hoVoucher.getLines().stream()
                .filter(l -> l.getAccount().getId().equals(bankOrCashAcc.getId()))
                .findFirst().orElseThrow().getId();

        // JNK deposit: POS-2083-84-000013 for NPR 1,000.00
        JournalVoucher jnkVoucher = JournalVoucher.createDraft(
                tenantId, companyId, "POS-2083-84-000013",
                JournalVoucherType.RECEIPT, txDate, fy.getId(), jnkBranch.id(),
                "JNK POS Cash Sale", "POS", "POS-2083-84-000013");
        JournalVoucherLine jnkBankLine = JournalVoucherLine.ofDebit(
                1, bankOrCashAcc, new BigDecimal("1000.00"),
                SubledgerType.NONE, null, null, "JNK Deposit", "POS-2083-84-000013");
        jnkVoucher.addLine(jnkBankLine);
        jnkVoucher.addLine(JournalVoucherLine.ofCredit(
                2, salesAcc, new BigDecimal("1000.00"),
                SubledgerType.NONE, null, null, "JNK Sales", "POS-2083-84-000013"));
        jnkVoucher.post("system");
        jnkVoucher = journalVoucherRepository.save(jnkVoucher);
        Long jnkLineId = jnkVoucher.getLines().stream()
                .filter(l -> l.getAccount().getId().equals(bankOrCashAcc.getId()))
                .findFirst().orElseThrow().getId();

        Role jnkRole = ensureFinanceReconRole(tenantId, "JNK_REC_" + suffix);
        User ryUser = User.create(
                tenantId, "ry-rec-" + suffix, "ry-rec-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "RY", "Janakpur", null, null, null, jnkBranch.id(), null);
        ryUser.activate(Instant.now());
        ryUser = userRepository.save(ryUser);
        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), ryUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));
        userRoleRepository.save(UserRole.assign(
                ryUser.getId(), jnkRole.getId(), tenantId, "system", Instant.now(), null, true));

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("FINANCE_VIEW", "FINANCE_UPDATE"));
        String ryToken = jwtService.generateAccessToken(
                ryUser.getId().toString(), tenantId, ryUser.getUsername(),
                ryUser.getEmail(), "RY Janakpur",
                List.of(jnkRole.getRoleCode()),
                List.of("FINANCE_VIEW", "FINANCE_UPDATE"));

        // 1. RY on JNK only sees POS-2083-84-000013 (NPR 1,000.00)
        mockMvc.perform(get("/api/v1/finance/reconciliation/statement")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("asOfDate", txDate.toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.glBookBalance").value(1000.0))
                .andExpect(jsonPath("$.totalUnclearedDeposits").value(1000.0))
                .andExpect(jsonPath("$.unclearedDepositsCount").value(1))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].voucherNumber").value("POS-2083-84-000013"));

        // 2. RY CSV export only includes POS-2083-84-000013
        MvcResult csvRes = mockMvc.perform(get("/api/v1/finance/reconciliation/statement/export/csv")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("asOfDate", txDate.toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andReturn();
        String csvBody = csvRes.getResponse().getContentAsString();
        assertThat(csvBody).contains("POS-2083-84-000013");
        assertThat(csvBody).doesNotContain("POS-2083-84-000011");

        // 3. RY gets 403 Forbidden on includeAllBranches=true (statement & export)
        mockMvc.perform(get("/api/v1/finance/reconciliation/statement")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("asOfDate", txDate.toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/finance/reconciliation/statement/export/csv")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 4. RY cannot reconcile/clear an HO voucher line (403), but CAN clear JNK's POS-2083-84-000013 line
        mockMvc.perform(post("/api/v1/finance/reconciliation/lines/reconcile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":" + hoLineId + ",\"clearedDate\":\"" + txDate + "\",\"bankReference\":\"BAD\"}")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/finance/reconciliation/lines/reconcile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":" + jnkLineId + ",\"clearedDate\":\"" + txDate + "\",\"bankReference\":\"JNK-STMT-1\"}")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isReconciled").value(true));

        // 5. HO admin with active HO branch sees 5,000; with includeAllBranches=true sees consolidated 6,000 (2 lines)
        mockMvc.perform(get("/api/v1/finance/reconciliation/statement")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("asOfDate", txDate.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.glBookBalance").value(5000.0))
                .andExpect(jsonPath("$.lines.length()").value(1));

        mockMvc.perform(get("/api/v1/finance/reconciliation/statement")
                        .param("accountId", bankOrCashAcc.getId().toString())
                        .param("asOfDate", txDate.toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.glBookBalance").value(6000.0))
                .andExpect(jsonPath("$.lines.length()").value(2));
    }

    private Role ensureFinanceReconRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ActionEntity updateAction = actionRepository.findByActionCode("UPDATE")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.UPDATE, true)));
        ResourceMaster finRes = resourceMasterRepository.findByResourceCode("FINANCE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "FINANCE", "Finance", "FINANCE", "Finance", ResourceStatus.ACTIVE, true)));
        Permission finView = permissionRepository.findByPermissionCode("FINANCE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, finRes, viewAction, "View Finance", "View finance")));
        Permission finUpdate = permissionRepository.findByPermissionCode("FINANCE_UPDATE")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, finRes, updateAction, "Update Finance", "Update finance")));
        Role role = Role.createCustom(tenantId, roleCode, "Branch Recon", "Branch-scoped bank reconciliation");
        role.assignPermission(finView, DataScope.ALL, "system");
        role.assignPermission(finUpdate, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
