package com.erp.business.reports.vat.annex10;

import java.math.BigDecimal;

public record VatReturnResponse(
        Long companyId,
        Long fiscalYearId,
        int nepaliMonth,
        // Section 1: Sales / Output VAT
        BigDecimal totalSales,
        BigDecimal taxExemptSales,
        BigDecimal zeroRatedExports,
        BigDecimal taxableSales,
        BigDecimal outputVatCollected,
        BigDecimal lessSalesReturnVat,
        BigDecimal netOutputVatPayable,
        // Section 2: Purchase / Input VAT
        BigDecimal totalLocalPurchases,
        BigDecimal taxExemptPurchases,
        BigDecimal taxableLocalPurchases,
        BigDecimal importPurchasesTaxable,
        BigDecimal capitalGoodsPurchases,
        BigDecimal totalEligibleInputVat,
        BigDecimal lessPurchaseReturnVat,
        BigDecimal netEligibleInputVat,
        // Section 3: Settlement
        BigDecimal previousMonthCreditBroughtForward,
        BigDecimal netVatPayableToGoN,
        BigDecimal netVatCarriedForward,
        // Extended combined purchase total (local + import gross total) for Annex 10 / BS Summary reconciliation
        BigDecimal importPurchasesTotal
) {
    public VatReturnResponse(
            Long companyId,
            Long fiscalYearId,
            int nepaliMonth,
            BigDecimal totalSales,
            BigDecimal taxExemptSales,
            BigDecimal zeroRatedExports,
            BigDecimal taxableSales,
            BigDecimal outputVatCollected,
            BigDecimal lessSalesReturnVat,
            BigDecimal netOutputVatPayable,
            BigDecimal totalLocalPurchases,
            BigDecimal taxExemptPurchases,
            BigDecimal taxableLocalPurchases,
            BigDecimal importPurchasesTaxable,
            BigDecimal capitalGoodsPurchases,
            BigDecimal totalEligibleInputVat,
            BigDecimal lessPurchaseReturnVat,
            BigDecimal netEligibleInputVat,
            BigDecimal previousMonthCreditBroughtForward,
            BigDecimal netVatPayableToGoN,
            BigDecimal netVatCarriedForward
    ) {
        this(
                companyId, fiscalYearId, nepaliMonth,
                totalSales, taxExemptSales, zeroRatedExports, taxableSales,
                outputVatCollected, lessSalesReturnVat, netOutputVatPayable,
                totalLocalPurchases, taxExemptPurchases, taxableLocalPurchases,
                importPurchasesTaxable, capitalGoodsPurchases,
                totalEligibleInputVat, lessPurchaseReturnVat, netEligibleInputVat,
                previousMonthCreditBroughtForward, netVatPayableToGoN, netVatCarriedForward,
                importPurchasesTaxable
        );
    }

    public BigDecimal totalPurchases() {
        BigDecimal local = totalLocalPurchases != null ? totalLocalPurchases : BigDecimal.ZERO;
        BigDecimal imp = importPurchasesTotal != null
                ? importPurchasesTotal
                : (importPurchasesTaxable != null ? importPurchasesTaxable : BigDecimal.ZERO);
        return local.add(imp);
    }

    public BigDecimal totalTaxablePurchases() {
        BigDecimal local = taxableLocalPurchases != null ? taxableLocalPurchases : BigDecimal.ZERO;
        BigDecimal imp = importPurchasesTaxable != null ? importPurchasesTaxable : BigDecimal.ZERO;
        return local.add(imp);
    }
}
