package com.erp.business.sales.integration;

import com.erp.business.pos.interfaces.integration.PosPendingSaleIntegrationJob;
import com.erp.business.pos.interfaces.integration.PosSaleLineSnapshot;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosSalesJobProcessorBranchTest {

    @Mock
    private PosSalesIntegrationPort posIntegrationPort;

    @Mock
    private SalesInvoiceService salesInvoiceService;

    @AfterEach
    void clear() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordFailurePersistsRootSqlCauseWithinColumnLimit() {
        PosSalesJobProcessor processor = new PosSalesJobProcessor(posIntegrationPort, salesInvoiceService);
        Exception failure = new IllegalStateException("JDBC exception executing SQL", new SQLException("column last_allocated_at does not exist"));

        processor.recordFailure(99L, failure);

        verify(posIntegrationPort).markJobFailedForRetry(eq(99L), eq("column last_allocated_at does not exist"), any());
    }

    @Test
    void processSingleJobPropagatesAndClearsBranchContextWithoutUserAuth() {
        SecurityContextHolder.clearContext();
        PosSalesJobProcessor processor = new PosSalesJobProcessor(posIntegrationPort, salesInvoiceService);

        PosPendingSaleIntegrationJob job = new PosPendingSaleIntegrationJob(
                99L,
                1L,
                10L,
                55L,
                4L,
                "cashier-1",
                7L,
                null,
                null,
                "Walk-in",
                null,
                LocalDate.now(),
                null,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new PosSaleLineSnapshot(
                        101L, "PCS", BigDecimal.ONE, new BigDecimal("100.00"),
                        BigDecimal.ZERO, "TAXABLE", new BigDecimal("13.00"), "Coffee")));

        when(posIntegrationPort.loadJobForProcessing(99L)).thenReturn(Optional.of(job));
        when(salesInvoiceService.createPosInvoice(eq(1L), eq(10L), any()))
                .thenAnswer(inv -> {
                    assertThat(BranchContext.getBranchId()).isEqualTo(7L);
                    return null;
                });

        processor.processSingleJob(99L);

        ArgumentCaptor<CreatePosInvoiceRequest> reqCaptor = ArgumentCaptor.forClass(CreatePosInvoiceRequest.class);
        verify(salesInvoiceService).createPosInvoice(eq(1L), eq(10L), reqCaptor.capture());
        verify(posIntegrationPort).markJobCompleted(99L);
        assertThat(reqCaptor.getValue().branchId()).isEqualTo(7L);
        assertThat(BranchContext.getBranchId()).isNull();
    }

    @Test
    void processSingleJobPropagatesAbbreviatedInvoiceType() {
        PosSalesJobProcessor processor = new PosSalesJobProcessor(posIntegrationPort, salesInvoiceService);

        PosPendingSaleIntegrationJob job = new PosPendingSaleIntegrationJob(
                100L,
                1L,
                10L,
                56L,
                4L,
                "cashier-1",
                7L,
                null,
                null,
                "Walk-in",
                null,
                LocalDate.now(),
                null,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new PosSaleLineSnapshot(
                        101L, "PCS", BigDecimal.ONE, new BigDecimal("100.00"),
                        BigDecimal.ZERO, "TAXABLE", new BigDecimal("13.00"), "Coffee")),
                "CASH",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "ABBREVIATED_TAX_INVOICE");

        when(posIntegrationPort.loadJobForProcessing(100L)).thenReturn(Optional.of(job));

        processor.processSingleJob(100L);

        ArgumentCaptor<CreatePosInvoiceRequest> reqCaptor = ArgumentCaptor.forClass(CreatePosInvoiceRequest.class);
        verify(salesInvoiceService).createPosInvoice(eq(1L), eq(10L), reqCaptor.capture());
        assertThat(reqCaptor.getValue().invoiceType())
                .isEqualTo(com.erp.business.sales.invoice.domain.SalesInvoiceType.ABBREVIATED_TAX_INVOICE);
    }
}
