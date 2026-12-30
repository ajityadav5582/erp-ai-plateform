package com.erp.business.procurement.purchaseinvoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.procurement.goodsreceipt.GoodsReceiptService;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.shared.finance.ActiveLoanPurchaseBillCheckPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanPurchaseBillGuardTest {

    @Mock private PurchaseInvoiceRepository invoiceRepository;
    @Mock private GoodsReceiptRepository receiptRepository;
    @Mock private ItemService itemService;
    @Mock private SupplierService supplierService;
    @Mock private TaxRateService taxRateService;
    @Mock private GoodsReceiptService goodsReceiptService;
    @Mock private BusinessContextAccessor context;
    @Mock private ActiveLoanPurchaseBillCheckPort activeLoanPort;

    private PurchaseInvoiceServiceImpl service;

    @BeforeEach
    void setUp() {
        BranchContext.setScope(new BranchContext.BranchScope(1L, Set.of(1L), false));
        service = new PurchaseInvoiceServiceImpl(
                invoiceRepository, receiptRepository, itemService, supplierService,
                taxRateService, goodsReceiptService, null, context
        );
        service.setActiveLoanPurchaseBillCheckPort(activeLoanPort);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    @DisplayName("Cancelling a PurchaseInvoice referenced by an ACTIVE loan is blocked with 409 Conflict")
    void cancelPurchaseInvoiceBlockedWhenActiveLoanExists() {
        PurchaseInvoice invoice = PurchaseInvoice.direct(
                "PINV-HP-01", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1),
                50L, "SUP-50", "Auto Dealer", "NPR", 1L, 1L, null
        );
        invoice.assignScope(1L, 10L);
        ReflectionTestUtils.setField(invoice, "id", 777L);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 777L))
                .thenReturn(Optional.of(invoice));
        when(activeLoanPort.hasActiveLoanForPurchaseBill(1L, 10L, 777L))
                .thenReturn(true);

        assertThatThrownBy(() -> service.cancel(1L, 10L, 777L, "Mistake", "admin"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ACTIVE loan references it");
    }
}
