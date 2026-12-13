package com.erp.business.pos.register;

import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosRegisterStatus;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosWarehouseUsageCheckerTest {

    @Mock private PosRegisterRepository registerRepository;
    @Mock private PosSessionRepository sessionRepository;

    @InjectMocks
    private PosWarehouseUsageChecker checker;

    @Test
    void blocksDeactivationWhenOpenSessionExists() {
        when(sessionRepository.existsOpenSessionForWarehouse(1L, 10L, 25L)).thenReturn(true);

        Optional<String> reason = checker.findDeactivationBlockReason(1L, 10L, 25L);

        assertThat(reason).isPresent();
        assertThat(reason.get()).contains("open POS session");
    }

    @Test
    void blocksDeactivationWhenActiveRegisterReferencesWarehouse() {
        PosRegister register = PosRegister.create("REG-KTM-01", "Front Counter", 25L, "WH-KTM", "KTM Store", 5L, "Kathmandu", null);
        when(sessionRepository.existsOpenSessionForWarehouse(1L, 10L, 25L)).thenReturn(false);
        when(registerRepository.findFirstByTenantIdAndCompanyIdAndWarehouseIdAndStatus(
                1L, 10L, 25L, PosRegisterStatus.ACTIVE)).thenReturn(Optional.of(register));

        Optional<String> reason = checker.findDeactivationBlockReason(1L, 10L, 25L);

        assertThat(reason).isPresent();
        assertThat(reason.get()).contains("REG-KTM-01");
    }

    @Test
    void allowsDeactivationWhenNoOpenSessionOrActiveRegisterExists() {
        when(sessionRepository.existsOpenSessionForWarehouse(1L, 10L, 25L)).thenReturn(false);
        when(registerRepository.findFirstByTenantIdAndCompanyIdAndWarehouseIdAndStatus(
                1L, 10L, 25L, PosRegisterStatus.ACTIVE)).thenReturn(Optional.empty());

        assertThat(checker.findDeactivationBlockReason(1L, 10L, 25L)).isEmpty();
    }
}
