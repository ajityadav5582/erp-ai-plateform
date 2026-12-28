package com.erp.business.inventory.batch.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BatchTraceResponse(
        Long itemId,
        String itemCode,
        String itemName,
        String batchNumber,
        BigDecimal quantityOnHand,
        LocalDate manufacturedDate,
        LocalDate expiryDate,
        List<SourceReceipt> sources,
        List<CustomerSale> sales
) {
    public record SourceReceipt(
            Long goodsReceiptId,
            String grnNumber,
            LocalDate receiptDate,
            String poNumber,
            String supplierName,
            BigDecimal quantity,
            BigDecimal unitCost,
            String warehouseName
    ) {
    }

    public record CustomerSale(
            Long salesInvoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            String customerName,
            String customerPanNumber,
            BigDecimal quantity,
            BigDecimal lineAmount,
            String status
    ) {
    }
}
