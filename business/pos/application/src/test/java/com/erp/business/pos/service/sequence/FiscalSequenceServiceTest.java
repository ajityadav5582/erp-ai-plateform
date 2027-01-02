package com.erp.business.pos.service.sequence;

import com.erp.platform.common.exception.FiscalYearOperationException;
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
class FiscalSequenceServiceTest {

    @Mock
    private FiscalBillSequenceRepository repository;

    @Test
    @DisplayName("nextNumber rejects null or non-positive fiscalYearId instead of writing 0L")
    void nextNumberRejectsMissingOrZeroFiscalYearId() {
        FiscalSequenceService service = new FiscalSequenceService(repository);

        assertThatThrownBy(() -> service.nextNumber(1L, 10L, null, "CREDIT_NOTE", "CN-083/84-"))
                .isInstanceOf(FiscalYearOperationException.class);
        assertThatThrownBy(() -> service.nextNumber(1L, 10L, 0L, "CREDIT_NOTE", "CN-083/84-"))
                .isInstanceOf(FiscalYearOperationException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("nextNumber rejects null or non-positive branchId instead of writing 0L")
    void nextNumberRejectsMissingOrZeroBranchId() {
        FiscalSequenceService service = new FiscalSequenceService(repository);

        assertThatThrownBy(() -> service.nextNumber(1L, 10L, null, 83L, "CREDIT_NOTE", "CN-083/84-"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.nextNumber(1L, 10L, 0L, 83L, "CREDIT_NOTE", "CN-083/84-"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("nextNumber scopes sequence lookup by positive branchId and company_fiscal_years.id")
    void nextNumberUsesPositiveFiscalYearId() {
        FiscalSequenceService service = new FiscalSequenceService(repository);
        FiscalBillSequenceEntity entity = new FiscalBillSequenceEntity();
        entity.setCurrentValue(4L);
        when(repository.findForUpdate(1L, 10L, 5L, 83L, "CREDIT_NOTE")).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String number = service.nextNumber(1L, 10L, 5L, 83L, "CREDIT_NOTE", "CN-083/84-");

        assertThat(number).isEqualTo("CN-083/84-0000005");
        verify(repository).findForUpdate(1L, 10L, 5L, 83L, "CREDIT_NOTE");
    }
}
