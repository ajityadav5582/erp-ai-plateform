package com.erp.business.sales.shared.numbering;

import com.erp.business.sales.shared.domain.DocumentSequence;
import com.erp.business.sales.shared.infrastructure.persistence.SalesDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesDocumentNumberServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH_ID = 101L;

    @Mock
    private SalesDocumentSequenceRepository sequenceRepository;

    @Mock
    private BusinessContextAccessor context;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    @DisplayName("After merging branch_id=0 (current_value=1) into HO, next allocation produces SL000002-HO-083/84 under HO branch")
    void nextFormattedNumberAllocatesUnderHeadOfficeAfterMerge() {
        DocumentSequence hoSequence = DocumentSequence.startAt(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_INVOICE", "FY5", 1L);
        when(context.resolveSequenceBranchId(COMPANY_ID, HO_BRANCH_ID, false)).thenReturn(HO_BRANCH_ID);
        when(sequenceRepository.findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_INVOICE", "FY5"))
                .thenReturn(Optional.of(hoSequence));
        when(sequenceRepository.save(any(DocumentSequence.class))).thenAnswer(inv -> inv.getArgument(0));

        SalesDocumentNumberService service = new SalesDocumentNumberService(sequenceRepository, context);

        String invoiceNo = service.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_INVOICE", "FY5", "SL", "HO", "083/84", 6);

        assertThat(invoiceNo).isEqualTo("SL000002-HO-083/84");
        assertThat(hoSequence.getBranchId()).isEqualTo(HO_BRANCH_ID);
        assertThat(hoSequence.getCurrentValue()).isEqualTo(2L);
        verify(sequenceRepository).findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_INVOICE", "FY5");
    }

    @Test
    @DisplayName("Calling SalesDocumentNumberService with null or 0L and no resolvable branch fails closed instead of writing 0L")
    void failsClosedWhenBranchMissingOrZero() {
        SalesDocumentNumberService serviceWithoutContext = new SalesDocumentNumberService(sequenceRepository);

        assertThatThrownBy(() -> serviceWithoutContext.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, null, "SALES_INVOICE", "FY5", "SL", "HO", "083/84", 6))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> serviceWithoutContext.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, 0L, "SALES_INVOICE", "FY5", "SL", "HO", "083/84", 6))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(sequenceRepository);
    }

    @Test
    @DisplayName("SalesDocumentNumberService resolves omitted branchId via BusinessContextAccessor.resolveSequenceBranchId")
    void resolvesNullBranchIdViaBusinessContextAccessor() {
        DocumentSequence hoSequence = DocumentSequence.startAt(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_ORDER", "FY5", 0L);
        when(context.resolveSequenceBranchId(COMPANY_ID, null, false)).thenReturn(HO_BRANCH_ID);
        when(sequenceRepository.findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_ORDER", "FY5"))
                .thenReturn(Optional.of(hoSequence));
        when(sequenceRepository.save(any(DocumentSequence.class))).thenAnswer(inv -> inv.getArgument(0));

        SalesDocumentNumberService service = new SalesDocumentNumberService(sequenceRepository, context);

        String orderNo = service.nextNumber(TENANT_ID, COMPANY_ID, null, "SALES_ORDER", "FY5", "SO-");

        assertThat(orderNo).isEqualTo("SO-000001");
        verify(context).resolveSequenceBranchId(COMPANY_ID, null, false);
        verify(sequenceRepository).findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_ORDER", "FY5");
    }
}
