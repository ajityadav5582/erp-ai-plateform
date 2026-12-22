package com.erp.platform.monolith;

import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end HTTP + JPA integration test verifying Customer 360° overview KPIs,
 * sub-endpoint branch isolation, cross-tenant 404 guards, and HO vs Consolidated access.
 */
@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class Customer360BranchIsolationIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JwtService jwtService;
    @Autowired private JdbcTemplate jdbcTemplate;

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

    @Autowired private CustomerRepository customerRepository;
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private CustomerReceiptRepository customerReceiptRepository;
    @Autowired private PosTransactionRepository posTransactionRepository;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Customer 360 overview, statement, invoices, receipts & POS orders enforce strict branch isolation + HO vs Consolidated KPIs")
    void customer360OverviewAndBranchIsolation() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "C360-" + suffix,
                "AK Restaurant Group",
                "AK Restaurant Group",
                "c360-" + suffix + "@erp.local",
                "9800000500",
                "https://c360.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-c360-" + suffix, "owner-c360-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 500000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        pan,
                        "Kathmandu",
                        "014222222",
                        "co-c360-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RESTAURANT,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null, null, "Thamel", "26", "Marg", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));

        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        LocalDate today = LocalDate.now();

        // Create Customer in tenant
        Customer customer = Customer.create(
                tenantId, companyId,
                "Himalayan Traders", "CUST-" + suffix, CustomerType.WHOLESALE,
                "himalayan-" + suffix + "@erp.local", "9801112233", "Lazimpat, Kathmandu",
                "301223344", true, new BigDecimal("10000.00"), 30, "NPR");
        customer = customerRepository.save(customer);

        // Create another tenant + customer to verify 404 cross-tenant isolation
        Tenant otherTenant = tenantRepository.save(Tenant.create(
                "OTH-" + suffix, "Other Tenant", "Other Tenant",
                "other-" + suffix + "@erp.local", "9800000599", "https://other.erp.local",
                "Asia/Kathmandu", "NPR", "en", IsolationStrategy.SHARED_SCHEMA));
        Customer foreignCustomer = Customer.create(
                otherTenant.getId(), companyId + 999L,
                "Foreign Buyer", "F-" + suffix, CustomerType.RETAIL,
                null, null, null, null, false, null, null, "NPR");
        foreignCustomer = customerRepository.save(foreignCustomer);

        // Seed Head Office (HO) Customer Activity:
        // 1. SI-HO-1: Total = 1,130.00, Paid = 500.00, Balance = 630.00 (PARTIALLY_PAID)
        SalesInvoice invHo1 = SalesInvoice.draft(
                "SI-C360-HO1-" + suffix, null, null, null, null,
                customer.getId(), customer.getCode(), customer.getName(), customer.getPanNumber(),
                today, today.plusDays(30), true, "NPR", fyId, hoBranch.getId(), null);
        invHo1.assignScope(tenantId, companyId);
        invHo1.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Catering Package", "SET",
                BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null));
        invHo1.issue("owner");
        invHo1.recordPayment(new BigDecimal("500.00"));
        invHo1 = salesInvoiceRepository.save(invHo1);

        // 2. SI-HO-2: Total = 2,260.00, Paid = 0.00, Balance = 2,260.00 (ISSUED)
        SalesInvoice invHo2 = SalesInvoice.draft(
                "SI-C360-HO2-" + suffix, null, null, null, null,
                customer.getId(), customer.getCode(), customer.getName(), customer.getPanNumber(),
                today, today.plusDays(30), true, "NPR", fyId, hoBranch.getId(), null);
        invHo2.assignScope(tenantId, companyId);
        invHo2.addLine(SalesInvoiceLine.create(
                1, 11L, "IT-2", "Banquet Service", "SET",
                new BigDecimal("2"), new BigDecimal("1000.00"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null));
        invHo2.issue("owner");
        invHo2 = salesInvoiceRepository.save(invHo2);

        // 3. Posted Receipt on HO: 900.00 total, 400.00 unallocated advance
        CustomerReceipt recHoPosted = CustomerReceipt.multi(
                "REC-C360-HO1-" + suffix,
                customer.getId(), customer.getCode(), customer.getName(),
                new BigDecimal("900.00"), new BigDecimal("400.00"),
                PaymentMethod.BANK_TRANSFER, today, fyId, hoBranch.getId(), "TXN-HO-1", "Partial + advance", "owner");
        recHoPosted.assignScope(tenantId, companyId);
        customerReceiptRepository.save(recHoPosted);

        // 4. Pending Clearance PDC Cheque on HO: 300.00
        CustomerReceipt recHoPdc = CustomerReceipt.multi(
                "REC-C360-PDC-" + suffix,
                customer.getId(), customer.getCode(), customer.getName(),
                new BigDecimal("300.00"), BigDecimal.ZERO,
                PaymentMethod.CHEQUE, today, fyId, hoBranch.getId(), "CHQ-8899", "PDC Cheque", "owner");
        recHoPdc.markPendingClearance(today.plusDays(10));
        recHoPdc.assignScope(tenantId, companyId);
        customerReceiptRepository.save(recHoPdc);

        // 5. POS Transaction linked to customer on HO
        PosTransaction posHo = PosTransaction.open(
                10L, 10L, 10L, "WH-MAIN", "Main Store",
                adminUser.getId().toString(), "owner", today, "2083-01-01",
                fyId, hoBranch.getId(), customer.getId(), customer.getCode(), customer.getName(),
                customer.getPanNumber(), "NPR", null);
        posHo.assignScope(tenantId, companyId);
        posHo = posTransactionRepository.save(posHo);
        jdbcTemplate.update(
                "UPDATE pos_transactions SET transaction_number = ?, status = 'COMPLETED', total_amount = 565.00, taxable_amount = 500.00, vat_amount = 65.00 WHERE id = ?",
                "POS-C360-HO-" + suffix, posHo.getId());

        // Branch-restricted user RY assigned ONLY to Janakpur Branch (JNK)
        Role ryRole = ensureCustomer360Role(tenantId, "JNK_C360_" + suffix);
        User ryUser = User.create(
                tenantId, "ry-c360-" + suffix, "ry-c360-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "RY", "Janakpur", null, null, null, jnkBranch.id(), null);
        ryUser.activate(Instant.now());
        ryUser = userRepository.save(ryUser);
        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), ryUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));
        userRoleRepository.save(UserRole.assign(
                ryUser.getId(), ryRole.getId(), tenantId, "system", Instant.now(), null, true));

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String ryToken = jwtService.generateAccessToken(
                ryUser.getId().toString(), tenantId, ryUser.getUsername(),
                ryUser.getEmail(), "RY Janakpur",
                List.of(ryRole.getRoleCode()),
                List.of("CUSTOMER_VIEW", "SALES_INVOICE_VIEW", "CUSTOMER_RECEIPT_VIEW", "POS_TRANSACTION_VIEW"));

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("CUSTOMER_VIEW", "SALES_INVOICE_VIEW", "CUSTOMER_RECEIPT_VIEW", "POS_TRANSACTION_VIEW"));

        // 1. RY on JNK sees 0.00 / empty rows for HO-only customer activity
        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/overview")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInvoiced").value(0.0))
                .andExpect(jsonPath("$.totalReceived").value(0.0))
                .andExpect(jsonPath("$.openBalance").value(0.0))
                .andExpect(jsonPath("$.unallocatedAdvance").value(0.0))
                .andExpect(jsonPath("$.pendingChequesAmount").value(0.0))
                .andExpect(jsonPath("$.pendingChequesCount").value(0))
                .andExpect(jsonPath("$.availableCredit").value(10000.0));

        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/statement")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closingBalance").value(0.0))
                .andExpect(jsonPath("$.lines").isEmpty());

        mockMvc.perform(get("/api/v1/sales/invoices")
                        .param("customerId", customer.getId().toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/v1/sales/receipts")
                        .param("customerId", customer.getId().toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/v1/pos/transactions")
                        .param("customerId", customer.getId().toString())
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        // 2. RY receives 403 Forbidden if requesting includeAllBranches=true across Customer 360 endpoints
        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/overview")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/statement")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/sales/invoices")
                        .param("customerId", customer.getId().toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/sales/receipts")
                        .param("customerId", customer.getId().toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/pos/transactions")
                        .param("customerId", customer.getId().toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 3. Cross-tenant / missing customer returns 404 Not Found
        mockMvc.perform(get("/api/v1/sales/customers/" + foreignCustomer.getId() + "/overview")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isNotFound());

        // 4. Add a Janakpur invoice (565.00 unpaid) so HO vs Consolidated KPIs differ accurately
        SalesInvoice invJnk = SalesInvoice.draft(
                "SI-C360-JNK1-" + suffix, null, null, null, null,
                customer.getId(), customer.getCode(), customer.getName(), customer.getPanNumber(),
                today, today.plusDays(30), true, "NPR", fyId, jnkBranch.id(), null);
        invJnk.assignScope(tenantId, companyId);
        invJnk.addLine(SalesInvoiceLine.create(
                1, 12L, "IT-3", "Janakpur Special", "SET",
                BigDecimal.ONE, new BigDecimal("500.00"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null));
        invJnk.issue("owner");
        salesInvoiceRepository.save(invJnk);

        // HO-scoped Admin Overview: 1130 + 2260 = 3390 invoiced; 900 received; 630 + 2260 = 2890 openBalance; 400 advance; 300 pending cheque; 7110 availableCredit
        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/overview")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consolidated").value(false))
                .andExpect(jsonPath("$.totalInvoiced").value(3390.0))
                .andExpect(jsonPath("$.totalReceived").value(900.0))
                .andExpect(jsonPath("$.openBalance").value(2890.0))
                .andExpect(jsonPath("$.unallocatedAdvance").value(400.0))
                .andExpect(jsonPath("$.availableCredit").value(7110.0))
                .andExpect(jsonPath("$.pendingChequesAmount").value(300.0))
                .andExpect(jsonPath("$.pendingChequesCount").value(1));

        // Consolidated Admin Overview (includeAllBranches=true): 3390 + 565 = 3955 invoiced; 2890 + 565 = 3455 openBalance; 6545 availableCredit
        mockMvc.perform(get("/api/v1/sales/customers/" + customer.getId() + "/overview")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consolidated").value(true))
                .andExpect(jsonPath("$.totalInvoiced").value(3955.0))
                .andExpect(jsonPath("$.totalReceived").value(900.0))
                .andExpect(jsonPath("$.openBalance").value(3455.0))
                .andExpect(jsonPath("$.unallocatedAdvance").value(400.0))
                .andExpect(jsonPath("$.availableCredit").value(6545.0))
                .andExpect(jsonPath("$.pendingChequesAmount").value(300.0))
                .andExpect(jsonPath("$.pendingChequesCount").value(1));

        // Admin sub-endpoints strictly filter by customerId & branch scope
        mockMvc.perform(get("/api/v1/sales/invoices")
                        .param("customerId", customer.getId().toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/sales/invoices")
                        .param("customerId", customer.getId().toString())
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/v1/pos/transactions")
                        .param("customerId", customer.getId().toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].transactionNumber").value("POS-C360-HO-" + suffix));
    }

    private Role ensureCustomer360Role(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ResourceMaster custRes = resourceMasterRepository.findByResourceCode("CUSTOMER")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "CUSTOMER", "Customer", "SALES", "Customers", ResourceStatus.ACTIVE, true)));
        ResourceMaster invRes = resourceMasterRepository.findByResourceCode("SALES_INVOICE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "SALES_INVOICE", "Sales Invoice", "SALES", "Sales Invoices", ResourceStatus.ACTIVE, true)));
        ResourceMaster recRes = resourceMasterRepository.findByResourceCode("CUSTOMER_RECEIPT")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "CUSTOMER_RECEIPT", "Customer Receipt", "SALES", "Customer Receipts", ResourceStatus.ACTIVE, true)));
        ResourceMaster posRes = resourceMasterRepository.findByResourceCode("POS_TRANSACTION")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "POS_TRANSACTION", "POS Transaction", "POS", "POS Transactions", ResourceStatus.ACTIVE, true)));

        Permission custView = permissionRepository.findByPermissionCode("CUSTOMER_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, custRes, viewAction, "View Customers", "View customers")));
        Permission invView = permissionRepository.findByPermissionCode("SALES_INVOICE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, invRes, viewAction, "View Invoices", "View sales invoices")));
        Permission recView = permissionRepository.findByPermissionCode("CUSTOMER_RECEIPT_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, recRes, viewAction, "View Receipts", "View customer receipts")));
        Permission posView = permissionRepository.findByPermissionCode("POS_TRANSACTION_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, posRes, viewAction, "View POS Transactions", "View POS transactions")));

        Role role = Role.createCustom(tenantId, roleCode, "Branch Customer 360", "Branch-scoped Customer 360 viewer");
        role.assignPermission(custView, DataScope.ALL, "system");
        role.assignPermission(invView, DataScope.ALL, "system");
        role.assignPermission(recView, DataScope.ALL, "system");
        role.assignPermission(posView, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
