package com.erp.business.pos.cbms;

import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erpai.integration.ird.config.IrdProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosCbmsControllerTest {

    @Mock
    private PosCbmsSyncWorker syncWorker;
    @Mock
    private PosTransactionRepository transactionRepository;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private IrdProperties irdProperties;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    private PosCbmsController controller;

    @BeforeEach
    void setUp() {
        controller = new PosCbmsController(syncWorker, transactionRepository, context, irdProperties);
        controller.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
        lenient().when(context.getTenantId()).thenReturn(1L);
        lenient().when(context.getCompanyId()).thenReturn(4L);
        lenient().when(irdProperties.isEnabled()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void getStatusScopesPendingCountToSelectedBranchForStandardUser() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        when(transactionRepository.countPendingCbmsByBranchOrNull(1L, 4L, 6L)).thenReturn(3L);

        Map<String, Object> body = controller.getStatus(null, false).getBody();

        assertThat(body).isNotNull();
        assertThat(body.get("pendingTransactions")).isEqualTo(3L);
        assertThat(body.get("enabled")).isEqualTo(true);
        assertThat(body.get("companyWide")).isEqualTo(false);
        verify(transactionRepository).countPendingCbmsByBranchOrNull(1L, 4L, 6L);
    }

    @Test
    void getStatusRejectsCompanyWideForNonAdminUser() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        assertThatThrownBy(() -> controller.getStatus(null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void getStatusAllowsCompanyWideCountForAllBranchesAdmin() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L, 7L), true));
        when(transactionRepository.countPendingCbms(1L, 4L)).thenReturn(9L);

        Map<String, Object> body = controller.getStatus(null, true).getBody();

        assertThat(body).isNotNull();
        assertThat(body.get("pendingTransactions")).isEqualTo(9L);
        assertThat(body.get("companyWide")).isEqualTo(true);
        verify(transactionRepository).countPendingCbms(1L, 4L);
    }
}
