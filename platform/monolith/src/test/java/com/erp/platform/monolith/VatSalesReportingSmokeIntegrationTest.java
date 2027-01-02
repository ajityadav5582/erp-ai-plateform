package com.erp.platform.monolith;

import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.listener.FinanceEventListener;
import com.erp.business.pos.domain.PosInvoiceType;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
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
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.SalesDeliveryCompletedEvent;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class VatSalesReportingSmokeIntegrationTest {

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
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private PosTransactionRepository posTransactionRepository;
    @Autowired private PurchaseInvoiceRepository purchaseInvoiceRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private FinanceEventListener financeEventListener;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Combined B2B Sales Invoice (mixed taxable + exempt) and POS Sale reconcile identically across Sales Book, Annex 5, VAT Summary, and VAT-201")
    void b2bMixedInvoiceAndPosSaleReconcileAcrossAllVatReports() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "VAT-" + suffix,
                "FMCG Group " + suffix,
                "FMCG Group",
                "fmcg-" + suffix + "@erp.local",
                "9800000300",
                "https://fmcg.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User owner = User.create(
                tenantId, "owner-" + suffix, "owner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        owner.activate(Instant.now());
        owner = userRepository.save(owner);

        String pan = String.format("%09d", 600000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                owner.getId(),
                new CreateCompanyRequest(
                        "FMCG & Agro Traders Pvt. Ltd. " + suffix,
                        pan,
                        "Kathmandu",
                        "014222333",
                        "co-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RETAIL,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null, null, "Kalimati", "13", "Main Road", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        BranchResponse br2 = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("BR2", "Pokhara Branch", "Pokhara", "6", null, null, null));

        // Reuse FY 2083/84 if auto-created, otherwise deactivate others and create it
        List<CompanyFiscalYear> existingFys = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        CompanyFiscalYear fy8384 = existingFys.stream()
                .filter(f -> "2083/84".equals(f.getCode()))
                .findFirst()
                .orElse(null);
        if (fy8384 == null) {
            for (CompanyFiscalYear existing : existingFys) {
                existing.deactivate();
                fiscalYearRepository.save(existing);
            }
            LocalDate fyStartAd = NepaliDate.of(2083, 4, 1).toAdDate();
            LocalDate fyEndAd = NepaliDate.of(2084, 3, BsCalendarData.daysInMonth(2084, 3)).toAdDate();
            fy8384 = CompanyFiscalYear.create(
                    tenantId, companyId, (short) 1,
                    "FY 2083/84", "2083/84",
                    "2083-04-01", "2084-03-31",
                    fyStartAd, fyEndAd,
                    FiscalYearType.NEPALI_BS);
            fy8384.activate();
            fy8384 = fiscalYearRepository.save(fy8384);
        } else if (!fy8384.isActive()) {
            for (CompanyFiscalYear existing : existingFys) {
                if (!existing.getId().equals(fy8384.getId()) && existing.isActive()) {
                    existing.deactivate();
                    fiscalYearRepository.save(existing);
                }
            }
            fy8384.activate();
            fy8384 = fiscalYearRepository.save(fy8384);
        }
        Long fyId = fy8384.getId();

        if (userBranchRepository.findByTenantIdAndUserIdAndBranchId(tenantId, owner.getId(), hoBranch.getId()).isEmpty()) {
            userBranchRepository.save(UserBranch.assign(
                    UUID.randomUUID(), owner.getId(), hoBranch.getId(),
                    tenantId, companyId, "system", Instant.now(), true));
        }
        Role role = ensureReportRole(tenantId, "VAT_VIEWER_" + suffix);
        userRoleRepository.save(UserRole.assign(
                owner.getId(), role.getId(), tenantId, "system", Instant.now(), null, true));

        LocalDate invoiceAd = LocalDate.of(2027, 1, 1); // BS 2083-09-17 (Poush 2083)
        LocalDate posAd = LocalDate.of(2027, 1, 2);     // BS 2083-09-18 (Poush 2083)

        Customer sagarmatha = Customer.builder()
                .code("CUST-01")
                .name("Sagarmatha Mart Pvt. Ltd.")
                .panNumber("600333444")
                .type(CustomerType.WHOLESALE)
                .vatRegistered(true)
                .currency("NPR")
                .isActive(true)
                .build();
        sagarmatha.assignScope(tenantId, companyId);
        sagarmatha = customerRepository.save(sagarmatha);

        // 1. Issued B2B Sales Invoice: SL000001-HO-083/84 (Taxable 750.00 + Exempt 2400.00 + VAT 97.50 = 3247.50)
        // Stored with branchId = null (matching pre-fix staging rows) to verify Head Office inclusion
        SalesInvoice b2bInvoice = SalesInvoice.draft(
                "SL000001-HO-083/84", null, null, null, null,
                sagarmatha.getId(), sagarmatha.getCode(), sagarmatha.getName(), sagarmatha.getPanNumber(),
                invoiceAd, invoiceAd.plusDays(15),
                true, "NPR", fyId, null, null);
        b2bInvoice.assignScope(tenantId, companyId);
        b2bInvoice.addLine(SalesInvoiceLine.create(
                1, 101L, "IT-TAX", "Sunflower Oil", "LTR",
                BigDecimal.ONE, new BigDecimal("750.00"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null));
        b2bInvoice.addLine(SalesInvoiceLine.create(
                2, 102L, "IT-EXM", "Basmati Rice", "BAG",
                BigDecimal.ONE, new BigDecimal("2400.00"), BigDecimal.ZERO,
                VatType.EXEMPT, BigDecimal.ZERO, null, null));
        b2bInvoice.issue("owner");
        salesInvoiceRepository.save(b2bInvoice);

        // 2. Completed POS Sale (un-invoiced): POS000001-HO-083/84 (Taxable 300.00 + VAT 39.00 = 339.00)
        PosTransaction posTx = PosTransaction.open(
                1L, 1L, 1L, "WH-HO", "HO Warehouse",
                owner.getId().toString(), "Owner Admin",
                posAd, "2083-09-18",
                fyId, hoBranch.getId(),
                null, "WALK-IN", "Walk-in Customer", null, "NPR", null);
        posTx.assignScope(tenantId, companyId);
        posTx.setTaxInvoice(true);
        posTx.assignInvoiceType(PosInvoiceType.TAX_INVOICE);
        posTx = posTransactionRepository.save(posTx);
        posTx.addLine(PosTransactionLine.of(
                1, 103L, "IT-POS", "Biscuit Pack", null, "PKT",
                BigDecimal.ONE, new BigDecimal("300.00"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13"), null));
        posTx.complete("POS000001-HO-083/84", PosPaymentMethod.CASH, new BigDecimal("339.00"),
                null, owner.getId().toString(), BigDecimal.ZERO);
        posTransactionRepository.save(posTx);

        // 3. Purchase Invoice (Poush 2083): Total 10,650.00, Exempt 5,000.00, Taxable 5,000.00, Input VAT 650.00
        PurchaseInvoice pi = PurchaseInvoice.direct(
                "PI-HO-083/84", invoiceAd, invoiceAd.plusDays(15), 21L, "SUP-1", "Agro Supplier",
                "NPR", hoBranch.getId(), fyId, null);
        pi.assignScope(tenantId, companyId);
        pi.setSupplierVatSnapshot("VAT_REGISTERED", "301000222", "301000222");
        PurchaseInvoiceLine piTaxLine = PurchaseInvoiceLine.direct(1, 201L, "IT-PUR-TAX", "Packaging Film", "ROL",
                BigDecimal.ONE, new BigDecimal("5000.00"), BigDecimal.ZERO, new BigDecimal("13"), null);
        piTaxLine.calculateTax(PurchaseTaxCategory.TAXABLE, new BigDecimal("5000.00"), BigDecimal.ONE, new BigDecimal("13"), false);
        pi.addLine(piTaxLine);
        PurchaseInvoiceLine piExmLine = PurchaseInvoiceLine.direct(2, 202L, "IT-PUR-EXM", "Raw Grain", "KG",
                BigDecimal.ONE, new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO, null);
        piExmLine.calculateTax(PurchaseTaxCategory.EXEMPT, new BigDecimal("5000.00"), BigDecimal.ONE, BigDecimal.ZERO, false);
        pi.addLine(piExmLine);
        purchaseInvoiceRepository.save(pi);

        // 4. Auto-posted Finance Journal Vouchers (PIV, COG, SV, POS)
        financeEventListener.onPurchaseInvoicePosted(new PurchaseInvoicePostedEvent(
                tenantId, companyId, hoBranch.getId(), fyId, pi.getId(), "sup-inv-001",
                invoiceAd, 21L, "SUP-1", "Agro Supplier", "301000222",
                new BigDecimal("10000.00"), new BigDecimal("5000.00"), new BigDecimal("5000.00"),
                new BigDecimal("650.00"), BigDecimal.ZERO, new BigDecimal("10650.00"), new BigDecimal("10650.00"),
                "STANDARD", Instant.now(), "owner", List.of(), BigDecimal.ZERO, BigDecimal.ZERO));
        financeEventListener.onSalesDeliveryCompleted(new SalesDeliveryCompletedEvent(
                tenantId, companyId, hoBranch.getId(), 501L, "DEL-000001",
                invoiceAd, 101L, "SO-000001",
                sagarmatha.getId(), sagarmatha.getName(), new BigDecimal("2500.00")));
        financeEventListener.onSalesInvoiceIssued(new SalesInvoiceIssuedEvent(
                tenantId, companyId, null, fyId, b2bInvoice.getId(),
                "SL000001-HO-083/84", sagarmatha.getId(), sagarmatha.getName(), sagarmatha.getPanNumber(),
                invoiceAd, new BigDecimal("3150.00"), BigDecimal.ZERO,
                new BigDecimal("750.00"), new BigDecimal("2400.00"),
                new BigDecimal("97.50"), new BigDecimal("3247.50"),
                "TAX_INVOICE", Instant.now(), "owner", List.of(), BigDecimal.ZERO));
        financeEventListener.onPosSaleCompleted(new PosSaleCompletedEvent(
                tenantId, companyId, hoBranch.getId(), fyId, posTx.getId(),
                "POS000001-HO-083/84", null, "Walk-in Customer", null, "CASH",
                new BigDecimal("300.00"), BigDecimal.ZERO,
                new BigDecimal("300.00"), BigDecimal.ZERO,
                new BigDecimal("39.00"), new BigDecimal("339.00"),
                new BigDecimal("339.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                posAd, Instant.now(), owner.getId().toString(), List.of(), BigDecimal.ZERO));

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String adminToken = jwtService.generateAccessToken(
                owner.getId().toString(), tenantId, owner.getUsername(),
                owner.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("REPORT_VIEW", "SALES_INVOICE_VIEW", "POS_TRANSACTION_VIEW", "CUSTOMER_VIEW", "FINANCE_VIEW"));

        // A. POS Sales Book (/api/v1/pos/reports/sales-book backing /reports/vat/sales-book?mode=vat)
        MvcResult salesBookRes = mockMvc.perform(get("/api/v1/pos/reports/sales-book")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode salesBookRows = objectMapper.readTree(salesBookRes.getResponse().getContentAsString());
        assertThat(List.of(salesBookRows.get(0).get("billNumber").asText(), salesBookRows.get(1).get("billNumber").asText()))
                .containsExactlyInAnyOrder("SL000001-HO-083/84", "POS000001-HO-083/84");

        // B. Official Annex 5 (/api/v1/reports/vat/annex-5) for Poush (month 9)
        mockMvc.perform(get("/api/v1/reports/vat/annex-5")
                        .param("fiscalYearId", fyId.toString())
                        .param("nepaliMonth", "9")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(2))
                .andExpect(jsonPath("$.grandTotalAmount").value(3586.50))
                .andExpect(jsonPath("$.totalTaxableAmount").value(1050.00))
                .andExpect(jsonPath("$.totalExemptAmount").value(2400.00))
                .andExpect(jsonPath("$.totalVatAmount").value(136.50));

        // C. VAT Summary by BS Month (/api/v1/reports/tax/vat-summary) -> Poush 2083 row
        MvcResult summaryRes = mockMvc.perform(get("/api/v1/reports/tax/vat-summary")
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode summaryJson = objectMapper.readTree(summaryRes.getResponse().getContentAsString());
        JsonNode poushRow = null;
        for (JsonNode m : summaryJson.get("months")) {
            if (m.get("nepaliMonth").asInt() == 9) {
                poushRow = m;
                break;
            }
        }
        assertThat(poushRow).isNotNull();
        assertThat(poushRow.get("totalSales").decimalValue()).isEqualByComparingTo("3586.50");
        assertThat(poushRow.get("taxableSales").decimalValue()).isEqualByComparingTo("1050.00");
        assertThat(poushRow.get("outputVat").decimalValue()).isEqualByComparingTo("136.50");
        assertThat(poushRow.get("totalPurchases").decimalValue()).isEqualByComparingTo("10650.00");
        assertThat(poushRow.get("taxablePurchases").decimalValue()).isEqualByComparingTo("5000.00");
        assertThat(poushRow.get("inputVat").decimalValue()).isEqualByComparingTo("650.00");
        assertThat(poushRow.get("netVatPayable").decimalValue()).isEqualByComparingTo("-513.50");

        // D. Sales Register VAT-201 (/api/v1/sales/register) for 2026-12-31 to 2027-01-02
        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", "2026-12-31")
                        .param("to", "2027-01-02")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(2))
                .andExpect(jsonPath("$.taxableSales").value(1050.00))
                .andExpect(jsonPath("$.exemptSales").value(2400.00))
                .andExpect(jsonPath("$.outputVat").value(136.50))
                .andExpect(jsonPath("$.netTaxableSales").value(1050.00))
                .andExpect(jsonPath("$.netOutputVat").value(136.50));

        // E. Branch isolation: BR2 sees 0 on all endpoints
        mockMvc.perform(get("/api/v1/pos/reports/sales-book")
                        .param("companyId", companyId.toString())
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", br2.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", "2026-12-31")
                        .param("to", "2027-01-02")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", br2.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(0))
                .andExpect(jsonPath("$.taxableSales").value(0.0));

        // F. Customer Detail Overview & Statement (/customers/{id}) for Head Office (HO)
        mockMvc.perform(get("/api/v1/sales/customers/" + sagarmatha.getId() + "/overview")
                        .param("branchId", hoBranch.getId().toString())
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoiced").value(3247.50))
                .andExpect(jsonPath("$.openBalance").value(3247.50));

        mockMvc.perform(get("/api/v1/sales/customers/" + sagarmatha.getId() + "/statement")
                        .param("branchId", hoBranch.getId().toString())
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoiced").value(3247.50))
                .andExpect(jsonPath("$.closingBalance").value(3247.50))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].documentNumber").value("SL000001-HO-083/84"));

        mockMvc.perform(get("/api/v1/sales/invoices")
                        .param("customerId", sagarmatha.getId().toString())
                        .param("branchId", hoBranch.getId().toString())
                        .param("includeAllBranches", "false")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].invoiceNumber").value("SL000001-HO-083/84"));

        // G. General Ledger (/api/v1/finance/ledger) for Head Office (HO)
        Long vatOutputAccountId = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2030")
                .orElseThrow().getId();
        Long salesRevenueAccountId = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "4010")
                .orElseThrow().getId();
        Long inventoryAssetAccountId = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1040")
                .orElseThrow().getId();

        mockMvc.perform(get("/api/v1/finance/ledger")
                        .param("accountId", vatOutputAccountId.toString())
                        .param("fromDate", "2027-01-01")
                        .param("toDate", "2027-01-02")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCredit").value(136.50))
                .andExpect(jsonPath("$.closingBalance").value(136.50))
                .andExpect(jsonPath("$.entries.length()").value(2));

        mockMvc.perform(get("/api/v1/finance/ledger")
                        .param("accountId", salesRevenueAccountId.toString())
                        .param("fromDate", "2027-01-01")
                        .param("toDate", "2027-01-02")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCredit").value(3450.00))
                .andExpect(jsonPath("$.closingBalance").value(3450.00))
                .andExpect(jsonPath("$.entries.length()").value(2));

        mockMvc.perform(get("/api/v1/finance/ledger")
                        .param("accountId", inventoryAssetAccountId.toString())
                        .param("fromDate", "2027-01-01")
                        .param("toDate", "2027-01-02")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDebit").value(10000.00))
                .andExpect(jsonPath("$.totalCredit").value(2500.00))
                .andExpect(jsonPath("$.closingBalance").value(7500.00))
                .andExpect(jsonPath("$.entries.length()").value(2));
    }

    private Role ensureReportRole(Long tenantId, String roleCode) {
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
        ResourceMaster customerRes = resourceMasterRepository.findByResourceCode("CUSTOMER")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "CUSTOMER", "Customer", "SALES", "Customers", ResourceStatus.ACTIVE, true)));
        ResourceMaster financeRes = resourceMasterRepository.findByResourceCode("FINANCE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "FINANCE", "Finance", "FINANCE", "Finance", ResourceStatus.ACTIVE, true)));

        Permission reportView = permissionRepository.findByPermissionCode("REPORT_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, reportRes, viewAction, "View Reports", "View reports")));
        Permission salesView = permissionRepository.findByPermissionCode("SALES_INVOICE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, salesRes, viewAction, "View Sales Invoices", "View sales invoices")));
        Permission posView = permissionRepository.findByPermissionCode("POS_TRANSACTION_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, posRes, viewAction, "View POS Transactions", "View POS transactions")));
        Permission customerView = permissionRepository.findByPermissionCode("CUSTOMER_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, customerRes, viewAction, "View Customers", "View customers")));
        Permission financeView = permissionRepository.findByPermissionCode("FINANCE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, financeRes, viewAction, "View Finance", "View finance")));

        Role role = Role.createCustom(tenantId, roleCode, "VAT Report Viewer", "Report viewer");
        role.assignPermission(reportView, DataScope.ALL, "system");
        role.assignPermission(salesView, DataScope.ALL, "system");
        role.assignPermission(posView, DataScope.ALL, "system");
        role.assignPermission(customerView, DataScope.ALL, "system");
        role.assignPermission(financeView, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
