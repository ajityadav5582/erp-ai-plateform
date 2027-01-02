package com.erp.platform.monolith;

import com.erp.business.pos.service.sequence.FiscalSequenceService;
import com.erp.business.pos.shared.numbering.PosDocumentNumberService;
import com.erp.business.sales.shared.domain.DocumentSequence;
import com.erp.business.sales.shared.infrastructure.persistence.SalesDocumentSequenceRepository;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.exception.BranchOperationException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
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
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class SequenceBranchScopingIntegrationTest {

    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CompanyService companyService;
    @Autowired private BranchRepository branchRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private SalesDocumentSequenceRepository salesSequenceRepository;
    @Autowired private SalesDocumentNumberService salesDocumentNumberService;
    @Autowired private PosDocumentNumberService posDocumentNumberService;
    @Autowired private FiscalSequenceService fiscalSequenceService;
    @Autowired private DocumentNumberService documentNumberService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Merged branch_id=0 sales sequence allocates SL000002-HO-083/84 under HO branch, 0L is rejected for branch-scoped sequences, and LOAN_PAYMENT/ALL works")
    void mergedZeroRowAllocatesUnderHoAndRejectsZeroForBranchScopedSequences() {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "SEQ-" + suffix,
                "Sequence Test Tenant",
                "Sequence Test Tenant",
                "seq-" + suffix + "@erp.local",
                "9800000300",
                "https://seq.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User owner = User.create(
                tenantId, "seqowner-" + suffix, "seqowner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Seq", "Owner", null, null, null, null, null);
        owner.activate(Instant.now());
        owner = userRepository.save(owner);

        String pan = String.format("%09d", 600000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                owner.getId(),
                new CreateCompanyRequest(
                        "Sequence Test Co " + suffix,
                        pan,
                        "Kathmandu",
                        "014333333",
                        "seqco-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.GENERAL_RETAIL,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null, null, "New Road", "1", "Street", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());

        String periodKey = "FY" + fyId;

        // Simulate legacy branch_id = 0 row (current_value = 1) merged into HO branch (as V131 performs on PostgreSQL)
        jdbcTemplate.update(
                "INSERT INTO sales_document_sequences (tenant_id, company_id, branch_id, document_type, period_key, current_value, last_allocated_at) " +
                        "VALUES (?, ?, 0, 'SALES_INVOICE', ?, 1, CURRENT_TIMESTAMP)",
                tenantId, companyId, periodKey);
        jdbcTemplate.update(
                "UPDATE sales_document_sequences SET branch_id = ? WHERE tenant_id = ? AND company_id = ? AND branch_id = 0 AND document_type = 'SALES_INVOICE' AND period_key = ?",
                hoBranch.getId(), tenantId, companyId, periodKey);

        String allocated = salesDocumentNumberService.nextFormattedNumber(
                tenantId, companyId, hoBranch.getId(), "SALES_INVOICE", periodKey, "SL", "HO", "083/84", 6);
        assertThat(allocated).isEqualTo("SL000002-HO-083/84");

        List<DocumentSequence> zeroRows = salesSequenceRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                        tenantId, companyId, 0L, "SALES_INVOICE", periodKey)
                .stream().toList();
        assertThat(zeroRows).isEmpty();
        DocumentSequence hoSeq = salesSequenceRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                        tenantId, companyId, hoBranch.getId(), "SALES_INVOICE", periodKey)
                .orElseThrow();
        assertThat(hoSeq.getCurrentValue()).isEqualTo(2L);

        // Passing 0L explicitly for branch-scoped sequence allocators fails closed
        assertThatThrownBy(() -> salesDocumentNumberService.nextFormattedNumber(
                tenantId, companyId, 0L, "SALES_INVOICE", periodKey, "SL", "HO", "083/84", 6))
                .isInstanceOf(BranchOperationException.class);
        assertThatThrownBy(() -> posDocumentNumberService.nextFormattedNumber(
                tenantId, companyId, 0L, "POS_TRANSACTION", periodKey, "POS", "HO", "083/84", 6))
                .isInstanceOf(BranchOperationException.class);
        assertThatThrownBy(() -> fiscalSequenceService.nextNumber(
                tenantId, companyId, 0L, fyId, "CREDIT_NOTE", "CN-083/84-"))
                .isInstanceOf(BranchOperationException.class);
        assertThatThrownBy(() -> documentNumberService.nextNumber(
                tenantId, companyId, 0L, "JOURNAL_VOUCHER", periodKey, "JV-"))
                .isInstanceOf(BranchOperationException.class);

        // Global LOAN_PAYMENT / ALL sequence continues working under branch_id = 0
        String loanPaymentNo = documentNumberService.nextNumber(
                tenantId, companyId, 0L, "LOAN_PAYMENT", "ALL", "LP-", 1);
        assertThat(loanPaymentNo).isEqualTo("LP-1");
    }
}
