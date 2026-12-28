package com.erp.business.sales.integration;

import com.erp.business.pos.interfaces.integration.PosPendingSaleIntegrationJob;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Executes POS sales integration jobs in discrete transactions so that
 * an individual job failure does not roll back an entire batch or trigger
 * infinite scheduler loops.
 */
@Slf4j
@Service
public class PosSalesJobProcessor {

    private final PosSalesIntegrationPort posIntegrationPort;
    private final SalesInvoiceService salesInvoiceService;

    private static final int MAX_ATTEMPTS = 5;
    private static final long LEASE_SECONDS = 60;

    @Autowired
    public PosSalesJobProcessor(ObjectProvider<PosSalesIntegrationPort> posIntegrationPortProvider,
                                SalesInvoiceService salesInvoiceService) {
        this(posIntegrationPortProvider.getIfAvailable(), salesInvoiceService);
    }

    PosSalesJobProcessor(PosSalesIntegrationPort posIntegrationPort, SalesInvoiceService salesInvoiceService) {
        this.posIntegrationPort = posIntegrationPort;
        this.salesInvoiceService = salesInvoiceService;
    }

    /**
     * Finds pending jobs and leases them in a dedicated short transaction,
     * releasing the database row lock immediately.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<Long> fetchAndLeasePendingJobs() {
        if (posIntegrationPort == null) {
            return List.of();
        }
        return posIntegrationPort.fetchAndLeasePendingJobs(MAX_ATTEMPTS, Instant.now().plusSeconds(LEASE_SECONDS));
    }

    /**
     * Processes a single leased job in its own isolated transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processSingleJob(Long jobId) {
        if (posIntegrationPort == null) {
            return;
        }
        PosPendingSaleIntegrationJob job = posIntegrationPort.loadJobForProcessing(jobId)
                .orElseThrow(() -> new IllegalStateException("Integration job not found: " + jobId));

        try {
            TenantContext.setTenantId(String.valueOf(job.tenantId()));
            RequestContext.setTenantId(String.valueOf(job.tenantId()));
            RequestContext.setCompanyId(String.valueOf(job.companyId()));
            if (job.fiscalYearId() != null) {
                RequestContext.setFiscalYearId(String.valueOf(job.fiscalYearId()));
            }
            if (job.cashierId() != null) {
                RequestContext.setUserId(job.cashierId());
            }
            if (job.branchId() != null) {
                BranchContext.setBranchId(job.branchId());
            }

            List<InvoiceLineRequest> lines = job.lines().stream()
                    .map(l -> new InvoiceLineRequest(
                            l.itemId(),
                            l.uomCode(),
                            l.quantity(),
                            l.unitPrice(),
                            l.discountPercentage(),
                            VatType.valueOf(l.vatType()),
                            l.vatRate(),
                            l.description()))
                    .toList();

            SalesInvoiceType salesInvoiceType = SalesInvoiceType.ABBREVIATED_TAX_INVOICE.name().equalsIgnoreCase(job.invoiceType())
                    ? SalesInvoiceType.ABBREVIATED_TAX_INVOICE
                    : SalesInvoiceType.TAX_INVOICE;

            CreatePosInvoiceRequest request = new CreatePosInvoiceRequest(
                    job.posTransactionId(),
                    job.customerId(),
                    job.customerCode(),
                    job.customerName(),
                    job.customerPanNumber(),
                    job.transactionDate(),
                    job.notes(),
                    lines,
                    job.discountAmount(),
                    job.serviceChargeAmount(),
                    job.deliveryCharge(),
                    job.branchId(),
                    job.paymentMethod(),
                    job.splitCashAmount(),
                    job.splitDigitalAmount(),
                    salesInvoiceType);

            salesInvoiceService.createPosInvoice(job.tenantId(), job.companyId(), request);
            posIntegrationPort.markJobCompleted(jobId);
        } finally {
            BranchContext.clear();
            TenantContext.clear();
            RequestContext.clear();
        }
    }

    private String rootCauseMessage(Throwable failure) {
        Throwable root = failure;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(root);
        while (root.getCause() != null && seen.add(root.getCause())) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.isBlank()) {
            message = root.getClass().getSimpleName();
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    /**
     * Records the root cause in an isolated transaction without affecting other jobs.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long jobId, Exception ex) {
        if (posIntegrationPort == null) {
            return;
        }
        try {
            Instant nextRetry = Instant.now().plusSeconds(60);
            posIntegrationPort.markJobFailedForRetry(jobId, rootCauseMessage(ex), nextRetry);
        } catch (Exception persistenceEx) {
            log.error("Failed to record failure for job {}: {}", jobId, persistenceEx.getMessage(), persistenceEx);
        }
    }
}
