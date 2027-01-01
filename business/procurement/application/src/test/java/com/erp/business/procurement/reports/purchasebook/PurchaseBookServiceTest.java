package com.erp.business.procurement.reports.purchasebook;

import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceLineRepository;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseBookServiceTest {

    @Mock
    private PurchaseInvoiceRepository repository;

    @Mock
    private PurchaseInvoiceLineRepository lineRepository;

    @Mock
    private BranchScopeGuard branchScopeGuard;

    @Test
    @DisplayName("Excludes non-VAT/no-PAN and 0-tax lines from taxable/input VAT and balances exempt + taxable + vat = total")
    void purchaseBookExcludesNonVatAndBalancesTotals() {
        PurchaseBookServiceImpl service = new PurchaseBookServiceImpl(repository, lineRepository);
        service.setBranchScopeGuard(branchScopeGuard);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false)).thenReturn(1L);

        LocalDate poushDate = LocalDate.of(2026, 12, 28);

        Object[] vatBill = new Object[]{
                1L, Date.valueOf(poushDate), "VAT-INV-001", "VAT Supplier Pvt Ltd", "301000111",
                new BigDecimal("117520.00"), new BigDecimal("104000.00"), new BigDecimal("13520.00"),
                false, null, "VAT_REGISTERED", null
        };
        Object[] nonVatBill = new Object[]{
                2L, Date.valueOf(poushDate), "SUP2-INV-001", "Unregistered Vendor", "",
                new BigDecimal("101700.00"), new BigDecimal("90000.00"), new BigDecimal("11700.00"),
                false, null, "PAN_ONLY", null
        };
        Object[] zeroTaxBill = new Object[]{
                3L, Date.valueOf(poushDate), "Sup-inv-00032", "Exempt Supplier", "600111222",
                new BigDecimal("4000.00"), new BigDecimal("4000.00"), BigDecimal.ZERO,
                false, null, "VAT_REGISTERED", null
        };

        PageRequest pageReq = PageRequest.of(0, 50);
        when(repository.findPurchaseBookByBranch(eq(1L), eq(3L), eq(3L), eq(null), eq(null), eq(null), eq(1L), eq(pageReq)))
                .thenReturn(new PageImpl<>(List.of(vatBill, nonVatBill, zeroTaxBill), pageReq, 3));

        when(lineRepository.aggregateByInvoiceAndTaxCategory(List.of(1L, 2L, 3L))).thenReturn(List.of(
                new Object[]{1L, "TAXABLE", new BigDecimal("104000.00"), new BigDecimal("104000.00"), new BigDecimal("13520.00")},
                new Object[]{2L, "NON_TAXABLE", new BigDecimal("101700.00"), BigDecimal.ZERO, BigDecimal.ZERO},
                new Object[]{3L, "NON_TAXABLE", new BigDecimal("4000.00"), BigDecimal.ZERO, BigDecimal.ZERO}
        ));

        PurchaseBookResponse resp = service.getPurchaseBook(1L, 3L, 3L, null, null, null, null, false, pageReq);

        assertThat(resp.rows()).hasSize(3);
        for (PurchaseBookRow row : resp.rows()) {
            BigDecimal sum = row.exemptPurchaseAmount()
                    .add(row.taxablePurchaseAmount())
                    .add(row.inputVatAmount());
            assertThat(sum).isEqualByComparingTo(row.totalPurchaseAmount());
        }

        assertThat(resp.totals().totalPurchaseAmount()).isEqualByComparingTo("223220.00");
        assertThat(resp.totals().exemptPurchaseAmount()).isEqualByComparingTo("105700.00");
        assertThat(resp.totals().taxablePurchaseAmount()).isEqualByComparingTo("104000.00");
        assertThat(resp.totals().inputVatAmount()).isEqualByComparingTo("13520.00");
    }

    @Test
    @DisplayName("Places verified import taxable and VAT in import columns while keeping non-VAT fallback non-taxable")
    void purchaseBookHandlesImportVatAndNullPanWithoutInflation() {
        PurchaseBookServiceImpl service = new PurchaseBookServiceImpl(repository, lineRepository);
        service.setBranchScopeGuard(branchScopeGuard);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, true)).thenReturn(null);

        LocalDate poushDate = LocalDate.of(2026, 12, 28);
        Object[] importBill = new Object[]{
                10L, Date.valueOf(poushDate), "IMP-001", "Global Exporter", "",
                new BigDecimal("1760.00"), new BigDecimal("1000.00"), new BigDecimal("260.00"),
                true, "CUS-83-01", "UNREGISTERED", new BigDecimal("2000.00")
        };

        PageRequest pageReq = PageRequest.of(0, 50);
        when(repository.findPurchaseBook(any(), any(), any(), any(), any(), any(), eq(pageReq)))
                .thenReturn(new PageImpl<>(List.<Object[]>of(importBill), pageReq, 1));
        when(lineRepository.aggregateByInvoiceAndTaxCategory(List.of(10L))).thenReturn(List.<Object[]>of(
                new Object[]{10L, "TAXABLE", new BigDecimal("1000.00"), new BigDecimal("1000.00"), new BigDecimal("260.00")}
        ));

        PurchaseBookResponse resp = service.getPurchaseBook(1L, 3L, 3L, null, null, null, null, true, pageReq);

        assertThat(resp.totals().totalPurchaseAmount()).isEqualByComparingTo("1760.00");
        assertThat(resp.totals().importTaxableAmount()).isEqualByComparingTo("2000.00");
        assertThat(resp.totals().importVatAmount()).isEqualByComparingTo("260.00");
        assertThat(resp.totals().taxablePurchaseAmount()).isEqualByComparingTo("0.00");
        assertThat(resp.totals().inputVatAmount()).isEqualByComparingTo("0.00");
    }
}
