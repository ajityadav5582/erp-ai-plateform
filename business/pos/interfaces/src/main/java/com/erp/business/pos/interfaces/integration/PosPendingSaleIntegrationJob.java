package com.erp.business.pos.interfaces.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Immutable payload for an asynchronous POS-to-Sales invoice integration job.
 */
public record PosPendingSaleIntegrationJob(
        Long jobId,
        Long tenantId,
        Long companyId,
        Long posTransactionId,
        Long fiscalYearId,
        String cashierId,
        Long branchId,
        Long customerId,
        String customerCode,
        String customerName,
        String customerPanNumber,
        LocalDate transactionDate,
        String notes,
        BigDecimal discountAmount,
        BigDecimal serviceChargeAmount,
        BigDecimal deliveryCharge,
        List<PosSaleLineSnapshot> lines,
        String paymentMethod,
        BigDecimal splitCashAmount,
        BigDecimal splitDigitalAmount,
        String invoiceType
) {
    public PosPendingSaleIntegrationJob(Long jobId, Long tenantId, Long companyId, Long posTransactionId,
                                        Long fiscalYearId, String cashierId, Long branchId, Long customerId,
                                        String customerCode, String customerName, String customerPanNumber,
                                        LocalDate transactionDate, String notes, BigDecimal discountAmount,
                                        BigDecimal serviceChargeAmount, BigDecimal deliveryCharge,
                                        List<PosSaleLineSnapshot> lines,
                                        String paymentMethod, BigDecimal splitCashAmount, BigDecimal splitDigitalAmount) {
        this(jobId, tenantId, companyId, posTransactionId, fiscalYearId, cashierId, branchId, customerId,
                customerCode, customerName, customerPanNumber, transactionDate, notes, discountAmount,
                serviceChargeAmount, deliveryCharge, lines, paymentMethod, splitCashAmount, splitDigitalAmount, null);
    }

    public PosPendingSaleIntegrationJob(Long jobId, Long tenantId, Long companyId, Long posTransactionId,
                                        Long fiscalYearId, String cashierId, Long branchId, Long customerId,
                                        String customerCode, String customerName, String customerPanNumber,
                                        LocalDate transactionDate, String notes, BigDecimal discountAmount,
                                        BigDecimal serviceChargeAmount, BigDecimal deliveryCharge,
                                        List<PosSaleLineSnapshot> lines) {
        this(jobId, tenantId, companyId, posTransactionId, fiscalYearId, cashierId, branchId, customerId,
                customerCode, customerName, customerPanNumber, transactionDate, notes, discountAmount,
                serviceChargeAmount, deliveryCharge, lines, "CASH", BigDecimal.ZERO, BigDecimal.ZERO, null);
    }
}
