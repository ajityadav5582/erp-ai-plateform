package com.erp.business.sales.register;

import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosSalesRegisterTotals;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.register.dto.SalesRegisterResponse;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalesRegisterServiceImplTest {
    @Mock SalesInvoiceRepository invoiceRepository;
    @Mock SalesReturnRepository returnRepository;
    @Mock BranchScopeGuard branchScopeGuard;
    @Mock BusinessContextAccessor context;
    @Mock PosSalesIntegrationPort posSalesIntegrationPort;
    @Mock BranchService branchService;

    @Test
    void registerForNonVatPosInvoicesHandlesNullTotalsAndKeepsBranchAndFiscalYearScope() {
        Long tenantId = 7L;
        Long companyId = 19L;
        Long branchId = 3L;
        Long fiscalYearId = 2083L;
        LocalDate from = LocalDate.of(2026, 7, 17);
        LocalDate to = LocalDate.of(2026, 12, 15);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false)).thenReturn(branchId);
        // Aggregate row as returned for legacy/non-VAT POS rows with null vat/tax totals.
        when(invoiceRepository.sumRegisterByBranchOrNull(eq(tenantId), eq(companyId), anyList(),
                eq(fiscalYearId), eq(from), eq(to), eq(branchId)))
                .thenReturn(new Object[]{null, new BigDecimal("1600.00"), null, null, 1L});
        when(returnRepository.sumRegisterByBranchOrNull(tenantId, companyId, ReturnStatus.POSTED,
                fiscalYearId, from, to, branchId))
                .thenReturn(new Object[]{null, null, 0L});

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(context.findFiscalYearId()).thenReturn(fiscalYearId);
        SalesRegisterServiceImpl service = new SalesRegisterServiceImpl(invoiceRepository, returnRepository);
        service.setBranchScopeGuard(branchScopeGuard);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new SalesRegisterController(service, context)).build();
        try {
            mockMvc.perform(get("/api/v1/sales/register").param("from", from.toString()).param("to", to.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.invoiceCount").value(1))
                    .andExpect(jsonPath("$.taxableSales").value(0.0))
                    .andExpect(jsonPath("$.exemptSales").value(1600.0))
                    .andExpect(jsonPath("$.zeroRatedSales").value(0.0))
                    .andExpect(jsonPath("$.outputVat").value(0.0))
                    .andExpect(jsonPath("$.netTaxableSales").value(0.0))
                    .andExpect(jsonPath("$.netOutputVat").value(0.0));
        } catch (Exception ex) {
            throw new AssertionError("Sales register GET should handle a non-VAT POS invoice", ex);
        }
        verify(invoiceRepository).sumRegisterByBranchOrNull(eq(tenantId), eq(companyId),
                eq(List.of(SalesInvoiceStatus.ISSUED, SalesInvoiceStatus.PARTIALLY_PAID, SalesInvoiceStatus.PAID)),
                eq(fiscalYearId), eq(from), eq(to), eq(branchId));
        verify(returnRepository).sumRegisterByBranchOrNull(tenantId, companyId, ReturnStatus.POSTED,
                fiscalYearId, from, to, branchId);
        verify(invoiceRepository, never()).sumRegister(anyLong(), anyLong(), anyList(), any(), any(), any());
    }

    @Test
    void nonAdminCannotBypassBranchScopeViaIncludeAllBranches() {
        SalesRegisterServiceImpl service = new SalesRegisterServiceImpl(invoiceRepository, returnRepository);
        service.setBranchScopeGuard(branchScopeGuard);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, true))
                .thenThrow(new com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException("denied"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        service.getRegister(1L, 2L, 3L, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), null, true))
                .isInstanceOf(com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException.class);
    }

    @Test
    void registerAggregatesIssuedB2bSalesInvoiceAndCompletedPosSaleForHeadOffice() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long hoBranchId = 5L;
        Long fiscalYearId = 83L;
        LocalDate from = LocalDate.of(2026, 12, 31);
        LocalDate to = LocalDate.of(2027, 1, 2);

        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false)).thenReturn(hoBranchId);
        when(branchService.getBranchById(tenantId, companyId, hoBranchId))
                .thenReturn(new BranchResponse(hoBranchId, tenantId, companyId, "HO", "Head Office",
                        null, null, true, null, null, null, null, BranchStatus.ACTIVE,
                        null, null, null, null, 0));

        // Issued B2B invoice SL000001-HO-083/84: taxable 750.00, exempt 2400.00, VAT 97.50
        when(invoiceRepository.sumRegisterByHeadOfficeBranch(eq(tenantId), eq(companyId), anyList(),
                eq(fiscalYearId), eq(from), eq(to), eq(hoBranchId)))
                .thenReturn(new Object[]{new BigDecimal("750.00"), new BigDecimal("2400.00"), BigDecimal.ZERO, new BigDecimal("97.50"), 1L});
        when(returnRepository.sumRegisterByBranchOrNull(tenantId, companyId, ReturnStatus.POSTED,
                fiscalYearId, from, to, hoBranchId))
                .thenReturn(new Object[]{BigDecimal.ZERO, BigDecimal.ZERO, 0L});

        // Completed POS sale POS000001-HO-083/84: taxable 300.00, exempt 0.00, VAT 39.00
        when(posSalesIntegrationPort.sumUninvoicedCompletedRegister(
                tenantId, companyId, fiscalYearId, from, to, hoBranchId, true))
                .thenReturn(new PosSalesRegisterTotals(
                        new BigDecimal("300.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("39.00"), 1L));

        SalesRegisterServiceImpl service = new SalesRegisterServiceImpl(invoiceRepository, returnRepository);
        service.setBranchScopeGuard(branchScopeGuard);
        service.setPosSalesIntegrationPort(posSalesIntegrationPort);
        service.setBranchService(branchService);

        SalesRegisterResponse res = service.getRegister(tenantId, companyId, fiscalYearId, from, to, null, false);

        org.assertj.core.api.Assertions.assertThat(res.invoiceCount()).isEqualTo(2L);
        org.assertj.core.api.Assertions.assertThat(res.taxableSales()).isEqualByComparingTo("1050.00");
        org.assertj.core.api.Assertions.assertThat(res.exemptSales()).isEqualByComparingTo("2400.00");
        org.assertj.core.api.Assertions.assertThat(res.outputVat()).isEqualByComparingTo("136.50");
        org.assertj.core.api.Assertions.assertThat(res.netTaxableSales()).isEqualByComparingTo("1050.00");
        org.assertj.core.api.Assertions.assertThat(res.netOutputVat()).isEqualByComparingTo("136.50");
    }
}
