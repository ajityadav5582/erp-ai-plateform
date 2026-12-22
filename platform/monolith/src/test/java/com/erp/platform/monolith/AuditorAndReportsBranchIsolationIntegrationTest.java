package com.erp.platform.monolith;

import com.erp.business.pos.audit.FiscalAuditService;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.domain.Action;
import com.erp.platform.identity.domain.ActionEntity;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.DataScope;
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
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import com.erpai.integration.ird.outbox.entity.IrdInvoiceType;
import com.erpai.integration.ird.outbox.entity.IrdSourceModule;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxEntity;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxStatus;
import com.erpai.integration.ird.outbox.repository.IrdSyncOutboxRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class AuditorAndReportsBranchIsolationIntegrationTest {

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
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private PurchaseInvoiceRepository purchaseInvoiceRepository;
    @Autowired private PosTransactionRepository posTransactionRepository;
    @Autowired private FiscalAuditService fiscalAuditService;
    @Autowired private IrdSyncOutboxRepository outboxRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("RY scoped to Janakpur Branch (JNK) sees 0 bills on /pos/auditor and 0 rows on statutory reports when data exists only under HO, and receives 403 for includeAllBranches=true")
    void ryOnJanakpurIsIsolatedFromHeadOfficeAuditorAndReports() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "AUD-" + suffix,
                "AK Restaurant Group",
                "AK Restaurant Group",
                "ak-" + suffix + "@erp.local",
                "9800000200",
                "https://ak.erp.local",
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

        String pan = String.format("%09d", 700000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        pan,
                        "Kathmandu",
                        "014222222",
                        "co-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RESTAURANT,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null, null, "Putalisadak", "29", "Street", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));

        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        LocalDate today = LocalDate.now();

        // Seed 4 HO SalesInvoices covering ISSUED, PARTIALLY_PAID, PAID, and CANCELLED (-> VOIDED)
        SalesInvoice invIssued = SalesInvoice.draft(
                "SI-HO-1-" + suffix, null, null, null, null,
                1L, "CUST-1", "HO Buyer Issued", "301000001", today, today.plusDays(15),
                true, "NPR", fyId, hoBranch.getId(), null);
        invIssued.assignScope(tenantId, companyId);
        invIssued.addLine(SalesInvoiceLine.create(1, 10L, "IT-1", "Momo", "PLT",
                BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13"), null, null));
        invIssued.issue("owner");
        invIssued = salesInvoiceRepository.save(invIssued);

        SalesInvoice invPartial = SalesInvoice.draft(
                "SI-HO-2-" + suffix, null, null, null, null,
                2L, "CUST-2", "HO Buyer Partial", "301000002", today, today.plusDays(15),
                true, "NPR", fyId, hoBranch.getId(), null);
        invPartial.assignScope(tenantId, companyId);
        invPartial.addLine(SalesInvoiceLine.create(1, 10L, "IT-1", "Momo", "PLT",
                BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13"), null, null));
        invPartial.issue("owner");
        invPartial.recordPayment(new BigDecimal("500.00"));
        invPartial = salesInvoiceRepository.save(invPartial);

        SalesInvoice invPaid = SalesInvoice.draft(
                "SI-HO-3-" + suffix, null, null, null, null,
                3L, "CUST-3", "HO Buyer Paid", "301000003", today, today.plusDays(15),
                true, "NPR", fyId, hoBranch.getId(), null);
        invPaid.assignScope(tenantId, companyId);
        invPaid.addLine(SalesInvoiceLine.create(1, 10L, "IT-1", "Momo", "PLT",
                BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13"), null, null));
        invPaid.issue("owner");
        invPaid.recordPayment(new BigDecimal("1130.00"));
        invPaid = salesInvoiceRepository.save(invPaid);

        SalesInvoice invVoided = SalesInvoice.draft(
                "SI-HO-4-" + suffix, null, null, null, null,
                4L, "CUST-4", "HO Buyer Voided", "301000004", today, today.plusDays(15),
                true, "NPR", fyId, hoBranch.getId(), null);
        invVoided.assignScope(tenantId, companyId);
        invVoided.addLine(SalesInvoiceLine.create(1, 10L, "IT-1", "Momo", "PLT",
                BigDecimal.ONE, new BigDecimal("500.00"), BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13"), null, null));
        invVoided.issue("owner");
        invVoided.cancel("owner", "Wrong customer entry");
        invVoided = salesInvoiceRepository.save(invVoided);

        // Seed HO Credit Note POS transaction for /voids
        PosTransaction hoCn = PosTransaction.open(
                10L, 10L, 10L, "WH-MAIN", "Main Store",
                adminUser.getId().toString(), "owner", today, "2083-01-01",
                fyId, hoBranch.getId(), null, null, "HO Return Guest", "301000005", "NPR", null);
        hoCn.assignScope(tenantId, companyId);
        hoCn = posTransactionRepository.save(hoCn);
        jdbcTemplate.update(
                "UPDATE pos_transactions SET transaction_number = ?, status = 'CREDIT_NOTE', void_reason = 'Returned item', total_amount = 226.00, taxable_amount = 200.00, vat_amount = 26.00 WHERE id = ?",
                "CN-HO-" + suffix, hoCn.getId());

        // Seed HO FiscalAuditLog and IRD CBMS Outbox entry
        fiscalAuditService.logAction(
                tenantId, companyId, hoBranch.getId(), "INVOICE_REPRINTED", "PosTransaction",
                String.valueOf(hoCn.getId()), adminUser.getId(), "owner", "{\"copy\":1}", "127.0.0.1");

        IrdSyncOutboxEntity outbox = IrdSyncOutboxEntity.builder()
                .tenantId(tenantId)
                .companyId(companyId)
                .sourceModule(IrdSourceModule.SALES)
                .sourceTransactionId(invIssued.getId())
                .invoiceNumber(invIssued.getInvoiceNumber())
                .invoiceType(IrdInvoiceType.SALES_BILL)
                .payloadJson("{}")
                .syncStatus(IrdSyncOutboxStatus.SYNCED)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .lastAttemptedAt(Instant.now())
                .lastResponseCode(200)
                .build();
        outboxRepository.save(outbox);

        // Seed HO PurchaseInvoice with TDS + open balance (triggers TDS Register, Aged Payables, Annex 8)
        PurchaseInvoice pi = PurchaseInvoice.direct(
                "PI-HO-" + suffix, today, today.plusDays(15), 21L, "SUP-1", "HO Supplier",
                "NPR", hoBranch.getId(), fyId, null);
        pi.assignScope(tenantId, companyId);
        pi.addLine(PurchaseInvoiceLine.direct(1, 10L, "IT-1", "Flour", "KG",
                new BigDecimal("10"), new BigDecimal("200.00"), BigDecimal.ZERO, new BigDecimal("13"), null));
        pi.configureTds(true, new BigDecimal("1.50"));
        purchaseInvoiceRepository.save(pi);

        // Create branch-restricted user RY assigned ONLY to Janakpur Branch (JNK)
        User ryUser = User.create(
                tenantId, "ry-" + suffix, "ry-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Ramesh", "Yadav", null, null, null, jnkBranch.id(), null);
        ryUser.activate(Instant.now());
        ryUser = userRepository.save(ryUser);

        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), ryUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));

        Role ryRole = ensureAuditorAndReportRole(tenantId, "JNK_AUDITOR_" + suffix);
        userRoleRepository.save(UserRole.assign(
                ryUser.getId(), ryRole.getId(), tenantId, "system", Instant.now(), null, true));

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String ryToken = jwtService.generateAccessToken(
                ryUser.getId().toString(), tenantId, ryUser.getUsername(),
                ryUser.getEmail(), "RY Janakpur",
                List.of(ryRole.getRoleCode()),
                List.of("REPORT_VIEW", "SALES_INVOICE_VIEW", "POS_TRANSACTION_VIEW"));

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("REPORT_VIEW", "SALES_INVOICE_VIEW", "POS_TRANSACTION_VIEW"));

        // 1. RY on JNK sees 0 bills / voids / audit logs / CBMS logs and empty dossier CSVs
        mockMvc.perform(get("/api/v1/pos/auditor/bills")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bills").isEmpty())
                .andExpect(jsonPath("$.gaps").isEmpty());

        mockMvc.perform(get("/api/v1/pos/auditor/voids")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/v1/pos/auditor/audit-trail")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/v1/pos/auditor/cbms-logs")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        MvcResult dossierResult = mockMvc.perform(get("/api/v1/pos/auditor/dossier")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andReturn();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(dossierResult.getResponse().getContentAsByteArray()))) {
            var entry = zis.getNextEntry();
            assertThat(entry).isNotNull();
            String csv = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(csv.trim()).isEqualTo("Bill No,Buyer,PAN,Total,Taxable,VAT,Status");
        }

        // 2. RY on JNK gets 403 Forbidden if requesting includeAllBranches=true on auditor or reports
        for (String path : List.of(
                "/api/v1/pos/auditor/bills",
                "/api/v1/pos/auditor/voids",
                "/api/v1/pos/auditor/audit-trail",
                "/api/v1/pos/auditor/cbms-logs",
                "/api/v1/pos/auditor/dossier",
                "/api/v1/pos/reports/sales-book",
                "/api/v1/reports/tax/tds-register",
                "/api/v1/reports/aging/receivables",
                "/api/v1/reports/aging/payables",
                "/api/v1/reports/vat/annex-5",
                "/api/v1/reports/vat/annex-8",
                "/api/v1/procurement/reports/purchase-book")) {
            mockMvc.perform(get(path)
                            .param("includeAllBranches", "true")
                            .header("Authorization", "Bearer " + ryToken)
                            .header("X-Company-Id", companyId.toString())
                            .header("X-Fiscal-Year-Id", fyId.toString())
                            .header("X-Branch-Id", jnkBranch.id().toString()))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", today.minusDays(1).toString())
                        .param("to", today.plusDays(1).toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 3. RY on JNK receives 0 rows on General Sales Register, e-TDS, Aged AR/AP, and VAT books
        mockMvc.perform(get("/api/v1/pos/reports/sales-book")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", today.minusDays(1).toString())
                        .param("to", today.plusDays(1).toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(0));

        mockMvc.perform(get("/api/v1/reports/tax/tds-register")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isEmpty());

        mockMvc.perform(get("/api/v1/reports/aging/receivables")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customers").isEmpty())
                .andExpect(jsonPath("$.grandTotalOutstanding").value(0));

        mockMvc.perform(get("/api/v1/reports/aging/payables")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suppliers").isEmpty())
                .andExpect(jsonPath("$.grandTotalOutstanding").value(0));

        mockMvc.perform(get("/api/v1/reports/vat/annex-5")
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isEmpty());

        mockMvc.perform(get("/api/v1/reports/vat/annex-8")
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isEmpty());

        mockMvc.perform(get("/api/v1/procurement/reports/purchase-book")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totals.totalPurchaseAmount").value(0));

        // 4. HO user sees accurate bill status projections (ISSUED, PARTIALLY_PAID, PAID, VOIDED) + all HO reports
        mockMvc.perform(get("/api/v1/procurement/reports/purchase-book")
                        .param("companyId", companyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.rows[0].invoiceNumber").value("PI-HO-" + suffix));
        mockMvc.perform(get("/api/v1/pos/auditor/bills")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bills.length()").value(5))
                .andExpect(jsonPath("$.bills[*].status", containsInAnyOrder(
                        "CREDIT_NOTE", "ISSUED", "PARTIALLY_PAID", "PAID", "VOIDED")));

        mockMvc.perform(get("/api/v1/pos/auditor/voids")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/pos/auditor/audit-trail")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/pos/auditor/cbms-logs")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // 5. Company-wide admin can toggle includeAllBranches=true even while on JNK header
        mockMvc.perform(get("/api/v1/pos/auditor/bills")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bills.length()").value(5));

        mockMvc.perform(get("/api/v1/reports/tax/tds-register")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(1));
    }

    private Role ensureAuditorAndReportRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ResourceMaster reportRes = resourceMasterRepository.findByResourceCode("REPORT")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "REPORT", "Report", "REPORTS", "Reports", ResourceStatus.ACTIVE, true)));
        ResourceMaster salesRes = resourceMasterRepository.findByResourceCode("SALES_INVOICE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "SALES_INVOICE", "Sales Invoice", "SALES", "Sales Invoices", ResourceStatus.ACTIVE, true)));
        ResourceMaster posRes = resourceMasterRepository.findByResourceCode("POS_TRANSACTION")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "POS_TRANSACTION", "POS Transaction", "POS", "POS Transactions", ResourceStatus.ACTIVE, true)));

        Permission reportView = permissionRepository.findByPermissionCode("REPORT_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, reportRes, viewAction, "View Reports", "View reports")));
        Permission salesView = permissionRepository.findByPermissionCode("SALES_INVOICE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, salesRes, viewAction, "View Sales Invoices", "View sales invoices")));
        Permission posView = permissionRepository.findByPermissionCode("POS_TRANSACTION_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, posRes, viewAction, "View POS Transactions", "View POS transactions")));

        Role role = Role.createCustom(tenantId, roleCode, "Branch Auditor & Reports", "Branch-scoped report viewer");
        role.assignPermission(reportView, DataScope.ALL, "system");
        role.assignPermission(salesView, DataScope.ALL, "system");
        role.assignPermission(posView, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
