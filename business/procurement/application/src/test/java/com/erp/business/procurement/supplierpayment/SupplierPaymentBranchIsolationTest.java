package com.erp.business.procurement.supplierpayment;

import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.business.procurement.supplierpayment.dto.SupplierPaymentResponse;
import com.erp.business.procurement.supplierpayment.infrastructure.persistence.SupplierPaymentRepository;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierPaymentBranchIsolationTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 2L;

    @Mock
    private SupplierPaymentRepository paymentRepository;
    @Mock
    private PurchaseInvoiceRepository invoiceRepository;
    @Mock
    private PurchaseReturnRepository purchaseReturnRepository;
    @Mock
    private ProcurementDocumentSequenceRepository sequenceRepository;
    @Mock
    private SupplierService supplierService;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private com.erp.platform.business.context.BusinessContextAccessor context;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    private SupplierPaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SupplierPaymentServiceImpl(
                paymentRepository,
                invoiceRepository,
                purchaseReturnRepository,
                sequenceRepository,
                supplierService,
                events,
                context
        );
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void findAllFailsClosedWithoutBranchForRestrictedUser() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));

        assertThatThrownBy(() -> service.findAll(TENANT_ID, COMPANY_ID, PageRequest.of(0, 20)))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void findAllRejectsUnauthorizedBranchSelection() {
        BranchContext.setScope(new BranchContext.BranchScope(9L, Set.of(5L), false));
        doThrow(new UnauthorizedBranchAccessException("Branch 9 denied"))
                .when(branchAccessEvaluator)
                .verifyBranchAccess(9L);

        assertThatThrownBy(() -> service.findAll(TENANT_ID, COMPANY_ID, PageRequest.of(0, 20)))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        verify(branchAccessEvaluator).verifyBranchAccess(9L);
    }

    @Test
    void findAllScopesToSelectedBranchWhenAuthorized() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        PageRequest pageable = PageRequest.of(0, 20);
        when(paymentRepository.findInScopeByBranchOrNull(TENANT_ID, COMPANY_ID, 5L, pageable))
                .thenReturn(new PageImpl<>(List.of()));

        Page<SupplierPaymentResponse> result = service.findAll(TENANT_ID, COMPANY_ID, pageable);

        assertThat(result).isEmpty();
        verify(paymentRepository).findInScopeByBranchOrNull(TENANT_ID, COMPANY_ID, 5L, pageable);
    }

    @Test
    void findAllAllowsCompanyWideReadForAdminWithoutBranchSelection() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));
        PageRequest pageable = PageRequest.of(0, 20);
        when(paymentRepository.findInScope(TENANT_ID, COMPANY_ID, pageable))
                .thenReturn(new PageImpl<>(List.of()));

        Page<SupplierPaymentResponse> result = service.findAll(TENANT_ID, COMPANY_ID, pageable);

        assertThat(result).isEmpty();
        verify(paymentRepository).findInScope(TENANT_ID, COMPANY_ID, pageable);
    }
}
