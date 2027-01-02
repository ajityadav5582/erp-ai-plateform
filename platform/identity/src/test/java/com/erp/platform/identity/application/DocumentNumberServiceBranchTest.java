package com.erp.platform.identity.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.exception.BranchOperationException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.shared.domain.DocumentSequence;
import com.erp.platform.shared.infrastructure.persistence.DocumentSequenceRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentNumberServiceBranchTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 20L;

    @Mock
    private DocumentSequenceRepository sequenceRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private UserBranchRepository userBranchRepository;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
        RequestContext.clear();
        TenantContext.clear();
    }

    @Test
    @DisplayName("Branch-scoped DocumentNumberService rejects null/0L when no branch resolves instead of coercing to 0L")
    void branchScopedRejectsMissingOrZeroBranch() {
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_ID)).thenReturn(List.of());

        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        RequestContext.setCompanyId(COMPANY_ID.toString());

        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(new IdentityBranchContextResolver(branchRepository, userBranchRepository));
        DocumentNumberService service = new DocumentNumberService(sequenceRepository, accessor);

        assertThatThrownBy(() -> service.nextNumber(TENANT_ID, COMPANY_ID, null, "JOURNAL_VOUCHER", "2083/84", "JV-"))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> service.nextNumber(TENANT_ID, COMPANY_ID, 0L, "JOURNAL_VOUCHER", "2083/84", "JV-"))
                .isInstanceOf(BranchOperationException.class);
        verifyNoInteractions(sequenceRepository);
    }

    @Test
    @DisplayName("Global LOAN_PAYMENT / ALL sequence with allowGlobal=true continues allocating under branch_id = 0L")
    void globalLoanPaymentSequenceAllocatesUnderZeroBranch() {
        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        RequestContext.setCompanyId(COMPANY_ID.toString());

        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(new IdentityBranchContextResolver(branchRepository, userBranchRepository));
        DocumentNumberService service = new DocumentNumberService(sequenceRepository, accessor);

        when(sequenceRepository.findForUpdate(TENANT_ID, COMPANY_ID, 0L, "LOAN_PAYMENT", "ALL"))
                .thenReturn(Optional.empty());
        when(sequenceRepository.save(any(DocumentSequence.class))).thenAnswer(inv -> inv.getArgument(0));

        String number = service.nextNumber(TENANT_ID, COMPANY_ID, 0L, "LOAN_PAYMENT", "ALL", "LP-", 1);

        assertThat(number).isEqualTo("LP-1");
        ArgumentCaptor<DocumentSequence> captor = ArgumentCaptor.forClass(DocumentSequence.class);
        verify(sequenceRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(0L);
        assertThat(captor.getValue().getDocumentType()).isEqualTo("LOAN_PAYMENT");
        assertThat(captor.getValue().getPeriodKey()).isEqualTo("ALL");
    }

    @Test
    @DisplayName("Branch-scoped DocumentNumberService resolves omitted branchId to company HO branch")
    void branchScopedResolvesToHeadOfficeWhenOmitted() {
        Branch ho = Branch.create(TENANT_ID, COMPANY_ID, "HO", "Head Office");
        ho.markAsHeadOffice();
        ReflectionTestUtils.setField(ho, "id", 77L);
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_ID)).thenReturn(List.of(ho));

        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        RequestContext.setCompanyId(COMPANY_ID.toString());

        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(new IdentityBranchContextResolver(branchRepository, userBranchRepository));
        DocumentNumberService service = new DocumentNumberService(sequenceRepository, accessor);

        when(sequenceRepository.findForUpdate(TENANT_ID, COMPANY_ID, 77L, "JOURNAL_VOUCHER", "2083/84"))
                .thenReturn(Optional.empty());
        when(sequenceRepository.save(any(DocumentSequence.class))).thenAnswer(inv -> inv.getArgument(0));

        String number = service.nextNumber(TENANT_ID, COMPANY_ID, null, "JOURNAL_VOUCHER", "2083/84", "JV-");

        assertThat(number).isEqualTo("JV-000001");
        verify(sequenceRepository).findForUpdate(TENANT_ID, COMPANY_ID, 77L, "JOURNAL_VOUCHER", "2083/84");
    }
}
