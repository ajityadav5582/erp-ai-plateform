package com.erp.business.pos.shared.numbering;

import com.erp.business.pos.shared.domain.DocumentSequence;
import com.erp.business.pos.shared.infrastructure.persistence.PosDocumentSequenceRepository;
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
class PosDocumentNumberServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH_ID = 101L;

    @Mock
    private PosDocumentSequenceRepository sequenceRepository;

    @Mock
    private BusinessContextAccessor context;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    @DisplayName("Calling PosDocumentNumberService with null or 0L and no resolvable branch fails closed instead of writing 0L")
    void failsClosedWhenBranchMissingOrZero() {
        PosDocumentNumberService service = new PosDocumentNumberService(sequenceRepository);

        assertThatThrownBy(() -> service.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, null, "POS_TRANSACTION", "FY5", "POS", "HO", "083/84", 6))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, 0L, "POS_TRANSACTION", "FY5", "POS", "HO", "083/84", 6))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(sequenceRepository);
    }

    @Test
    @DisplayName("PosDocumentNumberService routes allocation through BusinessContextAccessor.resolveSequenceBranchId")
    void allocatesThroughResolveSequenceBranchId() {
        DocumentSequence hoSequence = DocumentSequence.startAt(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "POS_TRANSACTION", "FY5", 1L);
        when(context.resolveSequenceBranchId(COMPANY_ID, HO_BRANCH_ID, false)).thenReturn(HO_BRANCH_ID);
        when(sequenceRepository.findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "POS_TRANSACTION", "FY5"))
                .thenReturn(Optional.of(hoSequence));
        when(sequenceRepository.save(any(DocumentSequence.class))).thenAnswer(inv -> inv.getArgument(0));

        PosDocumentNumberService service = new PosDocumentNumberService(sequenceRepository, context);

        String billNo = service.nextFormattedNumber(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "POS_TRANSACTION", "FY5", "POS", "HO", "083/84", 6);

        assertThat(billNo).isEqualTo("POS000002-HO-083/84");
        verify(context).resolveSequenceBranchId(COMPANY_ID, HO_BRANCH_ID, false);
        verify(sequenceRepository).findForUpdate(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "POS_TRANSACTION", "FY5");
    }
}
