package com.erp.platform.monolith;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.CashFlowStatementResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.FinancialReportService;
import com.erp.business.inventory.domain.ItemBatch;
import com.erp.business.inventory.infrastructure.persistence.ItemBatchRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceType;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.reports.aging.AgedPayablesResponse;
import com.erp.business.reports.aging.AgedReceivablesResponse;
import com.erp.business.reports.aging.AgedReportService;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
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
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class HeadOfficeLegacyReadIntegrationTest {

    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CompanyService companyService;
    @Autowired private BranchService branchService;
    @Autowired private BranchRepository branchRepository;
    @Autowired private AgedReportService agedReportService;
    @Autowired private FinancialReportService financialReportService;
    @Autowired private AccountGroupRepository groupRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private JournalVoucherRepository voucherRepository;
    @Autowired private ItemBatchRepository itemBatchRepository;
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private PurchaseInvoiceRepository purchaseInvoiceRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @Transactional
    @DisplayName("HO includes NULL/0 rows across AR/AP aging, finance reconciliation/aging/cashflow, and FEFO batches while non-HO remains strictly isolated")
    void headOfficeIncludesNullAndZeroLegacyRowsAndExcludesThemForNonHoBranch() {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "HO-" + suffix, "HO Legacy Tenant", "HO Legacy Tenant",
                "ho-" + suffix + "@erp.local", "9800000400", "https://ho.erp.local",
                "Asia/Kathmandu", "NPR", "en", IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User owner = User.create(
                tenantId, "hoowner-" + suffix, "hoowner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "HO", "Owner", null, null, null, null, null);
        owner.activate(Instant.now());
        owner = userRepository.save(owner);

        String pan = String.format("%09d", 500000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                owner.getId(),
                new CreateCompanyRequest(
                        "HO Legacy Co " + suffix, pan, "Kathmandu", "014222222",
                        "co-" + suffix + "@erp.local", CompanyType.PRIVATE_LIMITED,
                        BusinessType.GENERAL_RETAIL, FiscalYearType.NEPALI_BS, true,
                        pan, null, null, "New Road", "1", "Street", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndIsHeadOfficeTrue(tenantId, companyId)
                .orElseThrow();
        BranchResponse nonHoBranch = branchService.createBranch(
                tenantId, companyId, new CreateBranchRequest("BR2", "Pokhara Branch", null, null, null, null, null, null));

        JwtAuthenticatedUser principal = new JwtAuthenticatedUser(
                String.valueOf(owner.getId()),
                owner.getUsername(),
                owner.getEmail(),
                "HO Owner",
                tenantId,
                List.of("TENANT_ADMIN"),
                List.of("FINANCE_REPORT", "FINANCE_VIEW"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(
                                new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"),
                                new SimpleGrantedAuthority("FINANCE_REPORT"),
                                new SimpleGrantedAuthority("FINANCE_VIEW"))));
        TenantContext.setTenantId(tenantId.toString());

        LocalDate today = LocalDate.now();
        // 1. Legacy NULL-branch AR invoice and AP bill rows
        SalesInvoice nullAr = SalesInvoice.builder()
                .invoiceNumber("INV-NULL-" + suffix)
                .branchId(null)
                .customerId(1L)
                .customerCode("C-1")
                .customerName("Legacy Customer")
                .invoiceDate(today)
                .invoiceDateNp("2083-09-18")
                .dueDate(today)
                .isTaxInvoice(false)
                .invoiceType(SalesInvoiceType.TAX_INVOICE)
                .currency("NPR")
                .subtotalAmount(new BigDecimal("1500.00"))
                .exemptAmount(new BigDecimal("1500.00"))
                .totalAmount(new BigDecimal("1500.00"))
                .paidAmount(BigDecimal.ZERO)
                .balanceAmount(new BigDecimal("1500.00"))
                .status(SalesInvoiceStatus.ISSUED)
                .build();
        nullAr.assignScope(tenantId, companyId);
        salesInvoiceRepository.saveAndFlush(nullAr);

        PurchaseInvoice nullAp = PurchaseInvoice.builder()
                .invoiceNumber("PINV-NULL-" + suffix)
                .branchId(null)
                .invoiceType(PurchaseInvoiceType.DIRECT)
                .invoiceDate(today)
                .dueDate(today)
                .supplierId(2L)
                .supplierCode("S-1")
                .supplierName("Legacy Supplier")
                .currency("NPR")
                .subtotalAmount(new BigDecimal("2200.00"))
                .totalAmount(new BigDecimal("2200.00"))
                .netPayableAmount(new BigDecimal("2200.00"))
                .paidAmount(BigDecimal.ZERO)
                .balanceAmount(new BigDecimal("2200.00"))
                .status(PurchaseInvoiceStatus.APPROVED)
                .build();
        nullAp.assignScope(tenantId, companyId);
        purchaseInvoiceRepository.saveAndFlush(nullAp);

        AgedReceivablesResponse hoAr = agedReportService.generateAgedReceivables(tenantId, companyId, today, hoBranch.getId());
        AgedPayablesResponse hoAp = agedReportService.generateAgedPayables(tenantId, companyId, today, hoBranch.getId());
        AgedReceivablesResponse nonHoAr = agedReportService.generateAgedReceivables(tenantId, companyId, today, nonHoBranch.id());
        AgedPayablesResponse nonHoAp = agedReportService.generateAgedPayables(tenantId, companyId, today, nonHoBranch.id());

        assertThat(hoAr.grandTotalOutstanding()).isEqualByComparingTo("1500.00");
        assertThat(hoAp.grandTotalOutstanding()).isEqualByComparingTo("2200.00");
        assertThat(nonHoAr.grandTotalOutstanding()).isEqualByComparingTo("0.00");
        assertThat(nonHoAp.grandTotalOutstanding()).isEqualByComparingTo("0.00");

        // 2. Finance reconciliation, aging & cash flow with NULL and 0-branch vouchers
        AccountGroup assets = groupRepository.save(
                AccountGroup.create(tenantId, companyId, "1000-" + suffix, "Current Assets", "Asset", AccountRootType.ASSET, null, 1));
        AccountGroup income = groupRepository.save(
                AccountGroup.create(tenantId, companyId, "4000-" + suffix, "Revenue", "Rev", AccountRootType.REVENUE, null, 4));
        Account ar = accountRepository.save(
                Account.create(tenantId, companyId, null, assets, "1030", "Accounts Receivable", "AR",
                        AccountClassification.ACCOUNTS_RECEIVABLE, false, false, "NPR", true));
        Account cash = accountRepository.save(
                Account.create(tenantId, companyId, null, assets, "1010", "Cash in Hand", "Cash",
                        AccountClassification.CASH, true, false, "NPR", true));
        Account salesAcc = accountRepository.save(
                Account.create(tenantId, companyId, null, income, "4010", "Sales", "Sales",
                        AccountClassification.OPERATING_REVENUE, false, false, "NPR", true));

        JournalVoucher nullBranchJv = JournalVoucher.createDraft(
                tenantId, companyId, "JV-NULL-" + suffix, JournalVoucherType.JOURNAL, today,
                null, null, "Legacy NULL branch AR + Cash", "SALES", "INV-NULL-" + suffix);
        nullBranchJv.addLine(JournalVoucherLine.ofDebit(1, ar, new BigDecimal("500.00"), SubledgerType.CUSTOMER, 1L, "Legacy Customer", "AR", "INV"));
        nullBranchJv.addLine(JournalVoucherLine.ofCredit(2, salesAcc, new BigDecimal("500.00"), SubledgerType.NONE, null, null, "Rev", "INV"));
        nullBranchJv.post("tester");
        voucherRepository.save(nullBranchJv);

        JournalVoucher zeroBranchCashJv = JournalVoucher.createDraft(
                tenantId, companyId, "JV-ZERO-" + suffix, JournalVoucherType.RECEIPT, today,
                null, 0L, "Legacy 0L cash receipt", "RECEIPT", "RCT-ZERO-" + suffix);
        zeroBranchCashJv.addLine(JournalVoucherLine.ofDebit(1, cash, new BigDecimal("300.00"), SubledgerType.NONE, null, null, "Cash in", "RCT"));
        zeroBranchCashJv.addLine(JournalVoucherLine.ofCredit(2, ar, new BigDecimal("300.00"), SubledgerType.CUSTOMER, 1L, "Legacy Customer", "AR settle", "RCT"));
        zeroBranchCashJv.post("tester");
        voucherRepository.save(zeroBranchCashJv);

        BranchContext.setScope(new BranchContext.BranchScope(hoBranch.getId(), java.util.Set.of(hoBranch.getId()), true));
        ControlAccountReconciliationResponse hoRecon = financialReportService.reconcileControlAccount(
                tenantId, companyId, SubledgerType.CUSTOMER, hoBranch.getId(), today);
        ArApAgingReportResponse hoSubAging = financialReportService.generateAgingReport(
                tenantId, companyId, SubledgerType.CUSTOMER, hoBranch.getId(), today);
        CashFlowStatementResponse hoCashFlow = financialReportService.generateCashFlowStatement(
                tenantId, companyId, hoBranch.getId(), null, today.minusDays(1), today, false);

        BranchContext.setScope(new BranchContext.BranchScope(nonHoBranch.id(), java.util.Set.of(nonHoBranch.id()), true));
        ControlAccountReconciliationResponse nonHoRecon = financialReportService.reconcileControlAccount(
                tenantId, companyId, SubledgerType.CUSTOMER, nonHoBranch.id(), today);
        ArApAgingReportResponse nonHoSubAging = financialReportService.generateAgingReport(
                tenantId, companyId, SubledgerType.CUSTOMER, nonHoBranch.id(), today);
        CashFlowStatementResponse nonHoCashFlow = financialReportService.generateCashFlowStatement(
                tenantId, companyId, nonHoBranch.id(), null, today.minusDays(1), today, false);

        assertThat(hoRecon.glControlAccountBalance()).isEqualByComparingTo("200.00");
        assertThat(nonHoRecon.glControlAccountBalance()).isEqualByComparingTo("0.00");
        assertThat(hoSubAging.grandTotalOutstanding()).isEqualByComparingTo("200.00");
        assertThat(nonHoSubAging.grandTotalOutstanding()).isEqualByComparingTo("0.00");
        assertThat(hoCashFlow.netOperatingCashFlow()).isEqualByComparingTo("300.00");
        assertThat(nonHoCashFlow.netOperatingCashFlow()).isEqualByComparingTo("0.00");

        // 3. ItemBatchRepository.findFefoForUpdateByBranch includes branchId=0 only when includeZero=true (HO)
        jdbcTemplate.update("""
                INSERT INTO item_batches
                (tenant_id, company_id, branch_id, item_id, batch_number, quantity_on_hand, unit_cost, version)
                VALUES (?, ?, 0, 9901, 'B-ZERO-LEGACY', 5, 100, 0)
                """, tenantId, companyId);

        List<ItemBatch> hoBatches = itemBatchRepository.findFefoForUpdateByBranch(
                tenantId, companyId, hoBranch.getId(), 9901L, true);
        List<ItemBatch> nonHoBatches = itemBatchRepository.findFefoForUpdateByBranch(
                tenantId, companyId, nonHoBranch.id(), 9901L, false);

        assertThat(hoBatches).extracting(ItemBatch::getBatchNumber).containsExactly("B-ZERO-LEGACY");
        assertThat(nonHoBatches).isEmpty();
    }
}
