package com.erp.business.reports.tax.irdaudit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class IrdAuditDtos {

    private IrdAuditDtos() {
    }

    public record OneLakhPartyRow(
            String partyKey,
            String partyType,
            Long customerId,
            Long supplierId,
            String partyName,
            String partyCode,
            String panNumber,
            boolean missingPan,
            String address,
            String phone,
            String email,
            BigDecimal netTaxableSales,
            BigDecimal salesVat,
            BigDecimal grossSales,
            BigDecimal cashSales,
            BigDecimal creditSales,
            BigDecimal salesReturns,
            BigDecimal netTaxablePurchases,
            BigDecimal purchaseVat,
            BigDecimal grossPurchases,
            BigDecimal cashPurchases,
            BigDecimal creditPurchases,
            BigDecimal purchaseReturns,
            BigDecimal totalNetActivity,
            BigDecimal totalGrossActivity
    ) {
    }

    public record OneLakhPartiesResponse(
            String companyName,
            String companyLegalName,
            String companyPan,
            String companyAddress,
            Long fiscalYearId,
            String fiscalYearCode,
            LocalDate periodStartAd,
            LocalDate periodEndAd,
            String periodStartBs,
            String periodEndBs,
            BigDecimal threshold,
            String partyTypeFilter,
            int missingPanCount,
            List<OneLakhPartyRow> entries,
            BigDecimal totalNetSales,
            BigDecimal totalGrossSales,
            BigDecimal totalNetPurchases,
            BigDecimal totalGrossPurchases,
            BigDecimal totalNetActivity,
            int totalRecords
    ) {
    }

    public record Annexure13Row(
            int sn,
            String partyKey,
            String partyType,
            Long customerId,
            Long supplierId,
            String partyName,
            String panNumber,
            boolean missingPan,
            BigDecimal openingBalance,
            String openingBalanceSide,
            BigDecimal netTaxableSales,
            BigDecimal salesVat,
            BigDecimal grossSales,
            BigDecimal cashSales,
            BigDecimal creditSales,
            BigDecimal netTaxablePurchases,
            BigDecimal purchaseVat,
            BigDecimal grossPurchases,
            BigDecimal cashPurchases,
            BigDecimal creditPurchases,
            BigDecimal closingBalance,
            String closingBalanceSide
    ) {
    }

    public record WalkInPosSummary(
            int transactionCount,
            BigDecimal netTaxableSales,
            BigDecimal salesVat,
            BigDecimal grossSales,
            BigDecimal cashSales,
            BigDecimal creditSales
    ) {
    }

    public record Annexure13Response(
            String companyName,
            String companyLegalName,
            String companyPan,
            String companyAddress,
            Long fiscalYearId,
            String fiscalYearCode,
            LocalDate periodStartAd,
            LocalDate periodEndAd,
            String periodStartBs,
            String periodEndBs,
            int missingPanCount,
            List<Annexure13Row> entries,
            WalkInPosSummary walkInPosSummary,
            BigDecimal totalOpeningSigned,
            BigDecimal totalNetSales,
            BigDecimal totalSalesVat,
            BigDecimal totalGrossSales,
            BigDecimal totalNetPurchases,
            BigDecimal totalPurchaseVat,
            BigDecimal totalGrossPurchases,
            BigDecimal totalClosingSigned,
            int totalRecords
    ) {
    }

    public record BalanceConfirmationResponse(
            String companyName,
            String companyLegalName,
            String companyPan,
            String companyAddress,
            String companyPhone,
            String companyEmail,
            Long fiscalYearId,
            String fiscalYearCode,
            LocalDate periodStartAd,
            LocalDate periodEndAd,
            String periodStartBs,
            String periodEndBs,
            LocalDate asOfDateAd,
            String asOfDateBs,
            String partyType,
            Long partyId,
            String partyCode,
            String partyName,
            String partyPan,
            boolean missingPan,
            String partyAddress,
            String partyPhone,
            String partyEmail,
            BigDecimal openingBalance,
            String openingSide,
            BigDecimal periodDebit,
            BigDecimal periodCredit,
            BigDecimal closingBalance,
            String closingSide,
            int invoiceCount,
            BigDecimal totalInvoicedAmount,
            BigDecimal totalReturnedAmount,
            BigDecimal totalSettledAmount,
            BigDecimal outstandingInvoiceBalance
    ) {
    }

    public record PartyOptionDto(
            String partyType,
            Long partyId,
            String partyCode,
            String partyName,
            String panNumber,
            boolean missingPan,
            boolean active
    ) {
    }
}
