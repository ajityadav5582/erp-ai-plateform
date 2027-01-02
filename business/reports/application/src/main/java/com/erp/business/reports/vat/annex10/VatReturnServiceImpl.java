package com.erp.business.reports.vat.annex10;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class VatReturnServiceImpl implements VatReturnService {

    private final JdbcTemplate jdbc;

    @Autowired(required = false)
    private BusinessContextAccessor context;

    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    public VatReturnServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public VatReturnResponse compute(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth) {
        return compute(tenantId, companyId, fiscalYearId, nepaliMonth, null);
    }

    @Override
    public VatReturnResponse compute(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth, Long branchId) {
        Map<Integer, VatReturnResponse> byMonth = computeFiscalYearMonths(tenantId, companyId, fiscalYearId, branchId);
        return byMonth.getOrDefault(nepaliMonth, emptyResponse(companyId, fiscalYearId, nepaliMonth));
    }

    @Override
    public Map<Integer, VatReturnResponse> computeFiscalYearMonths(
            Long tenantId, Long companyId, Long fiscalYearId, Long branchId) {
        if (fiscalYearId == null || fiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }

        MonthlyAccumulator[] accumulators = new MonthlyAccumulator[13];
        for (int m = 1; m <= 12; m++) {
            accumulators[m] = new MonthlyAccumulator();
        }

        boolean includeNullBranch = branchId != null && isHeadOfficeBranch(tenantId, companyId, branchId);

        StringBuilder salesSql = new StringBuilder(
                "SELECT total_amount, taxable_amount, exempt_amount, zero_rated_amount, vat_amount, invoice_date, status " +
                        "FROM sales_invoices WHERE tenant_id = ? AND company_id = ? AND fiscal_year_id = ? " +
                        "AND status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID')");
        List<Object> salesParams = new ArrayList<>();
        salesParams.add(tenantId);
        salesParams.add(companyId);
        salesParams.add(fiscalYearId);
        if (branchId != null) {
            salesSql.append(includeNullBranch
                    ? " AND (branch_id = ? OR branch_id IS NULL)"
                    : " AND branch_id = ?");
            salesParams.add(branchId);
        }
        List<Map<String, Object>> sales = jdbc.queryForList(salesSql.toString(), salesParams.toArray());
        for (Map<String, Object> r : sales) {
            String status = str(r.get("status"));
            if (!"ISSUED".equalsIgnoreCase(status)
                    && !"PARTIALLY_PAID".equalsIgnoreCase(status)
                    && !"PAID".equalsIgnoreCase(status)) continue;
            LocalDate d = toLocalDate(r.get("invoice_date"));
            if (d == null) continue;
            NepaliDate nd;
            try { nd = NepaliDateConverter.fromAd(d); } catch (Exception e) { continue; }
            MonthlyAccumulator acc = accumulators[nd.month()];
            acc.totalSales = acc.totalSales.add(bd(r.get("total_amount")));
            acc.taxExemptSales = acc.taxExemptSales.add(bd(r.get("exempt_amount")));
            acc.zeroRatedExports = acc.zeroRatedExports.add(bd(r.get("zero_rated_amount")));
            acc.taxableSales = acc.taxableSales.add(bd(r.get("taxable_amount")));
            acc.outputVat = acc.outputVat.add(bd(r.get("vat_amount")));
        }

        // Incorporate retail POS transactions that were not converted to wholesale B2B invoices
        try {
            StringBuilder posSql = new StringBuilder(
                    "SELECT pt.total_amount, pt.taxable_amount, pt.exempt_amount, pt.zero_rated_amount, pt.vat_amount, pt.transaction_date, pt.status " +
                            "FROM pos_transactions pt " +
                            "WHERE pt.tenant_id = ? AND pt.company_id = ? AND pt.status = 'COMPLETED' " +
                            "  AND pt.fiscal_year_id = ? " +
                            "  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id)");
            List<Object> posParams = new ArrayList<>();
            posParams.add(tenantId);
            posParams.add(companyId);
            posParams.add(fiscalYearId);
            if (branchId != null) {
                posSql.append(includeNullBranch
                        ? " AND (pt.branch_id = ? OR pt.branch_id IS NULL)"
                        : " AND pt.branch_id = ?");
                posParams.add(branchId);
            }
            List<Map<String, Object>> posSales = jdbc.queryForList(posSql.toString(), posParams.toArray());
            for (Map<String, Object> r : posSales) {
                LocalDate d = toLocalDate(r.get("transaction_date"));
                if (d == null) continue;
                NepaliDate nd;
                try { nd = NepaliDateConverter.fromAd(d); } catch (Exception e) { continue; }
                MonthlyAccumulator acc = accumulators[nd.month()];
                acc.totalSales = acc.totalSales.add(bd(r.get("total_amount")));
                acc.taxExemptSales = acc.taxExemptSales.add(bd(r.get("exempt_amount")));
                acc.zeroRatedExports = acc.zeroRatedExports.add(bd(r.get("zero_rated_amount")));
                acc.taxableSales = acc.taxableSales.add(bd(r.get("taxable_amount")));
                acc.outputVat = acc.outputVat.add(bd(r.get("vat_amount")));
            }
        } catch (Exception ignored) {
            // Allows standalone operation when pos_transactions is not queried
        }

        StringBuilder srSql = new StringBuilder(
                "SELECT vat_amount, return_date FROM sales_returns WHERE tenant_id = ? AND company_id = ? AND fiscal_year_id = ?");
        List<Object> srParams = new ArrayList<>();
        srParams.add(tenantId);
        srParams.add(companyId);
        srParams.add(fiscalYearId);
        if (branchId != null) {
            srSql.append(" AND branch_id = ?");
            srParams.add(branchId);
        }
        List<Map<String, Object>> sreturns = jdbc.queryForList(srSql.toString(), srParams.toArray());
        for (Map<String, Object> r : sreturns) {
            LocalDate d = toLocalDate(r.get("return_date"));
            if (d == null) continue;
            NepaliDate nd;
            try { nd = NepaliDateConverter.fromAd(d); } catch (Exception e) { continue; }
            accumulators[nd.month()].lessSalesReturnVat =
                    accumulators[nd.month()].lessSalesReturnVat.add(bd(r.get("vat_amount")));
        }

        StringBuilder purSql = new StringBuilder(
                "SELECT pi.total_amount, pi.subtotal_amount, pi.tax_amount, pi.invoice_date, pi.status, pi.is_import, " +
                        "COALESCE(NULLIF(BTRIM(pi.supplier_vat_registration_status), ''), NULLIF(BTRIM(s.vat_registration_status), '')) AS supplier_vat_registration_status, " +
                        "COALESCE(NULLIF(BTRIM(pi.supplier_tax_id), ''), NULLIF(BTRIM(pi.supplier_vat_registration_number), ''), NULLIF(BTRIM(s.tax_id), ''), NULLIF(BTRIM(s.vat_registration_number), '')) AS supplier_pan, " +
                        "(SELECT COUNT(*) FROM purchase_invoice_lines pil WHERE pil.purchase_invoice_id = pi.id) AS line_count, " +
                        "(SELECT COALESCE(SUM(pil.taxable_amount), 0) FROM purchase_invoice_lines pil " +
                        " WHERE pil.purchase_invoice_id = pi.id AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS verified_line_taxable, " +
                        "(SELECT COALESCE(SUM(pil.tax_amount), 0) FROM purchase_invoice_lines pil " +
                        " WHERE pil.purchase_invoice_id = pi.id AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS verified_line_tax, " +
                        "(SELECT COALESCE(SUM(COALESCE(pil.customs_value, pil.line_amount) + COALESCE(pil.customs_duty, 0) + COALESCE(pil.excise_amount, 0)), pi.subtotal_amount) " +
                        " FROM purchase_invoice_lines pil WHERE pil.purchase_invoice_id = pi.id " +
                        " AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS import_taxable_base " +
                        "FROM purchase_invoices pi " +
                        "LEFT JOIN suppliers s ON s.id = pi.supplier_id AND s.tenant_id = pi.tenant_id " +
                        "WHERE pi.tenant_id = ? AND pi.company_id = ? AND pi.fiscal_year_id = ?");
        List<Object> purParams = new ArrayList<>();
        purParams.add(tenantId);
        purParams.add(companyId);
        purParams.add(fiscalYearId);
        if (branchId != null) {
            purSql.append(" AND pi.branch_id = ?");
            purParams.add(branchId);
        }
        List<Map<String, Object>> purchases = jdbc.queryForList(purSql.toString(), purParams.toArray());
        for (Map<String, Object> r : purchases) {
            String status = str(r.get("status"));
            if ("CANCELLED".equalsIgnoreCase(status) || "DRAFT".equalsIgnoreCase(status)) continue;
            LocalDate d = toLocalDate(r.get("invoice_date"));
            if (d == null) continue;
            NepaliDate nd;
            try { nd = NepaliDateConverter.fromAd(d); } catch (Exception e) { continue; }
            MonthlyAccumulator acc = accumulators[nd.month()];
            BigDecimal total = bd(r.get("total_amount"));
            BigDecimal subtotal = bd(r.get("subtotal_amount"));
            BigDecimal headerTax = bd(r.get("tax_amount"));
            boolean isImport = Boolean.TRUE.equals(r.get("is_import"))
                    || "true".equalsIgnoreCase(String.valueOf(r.get("is_import")));
            boolean hasSupplierMeta = r.containsKey("supplier_vat_registration_status") || r.containsKey("supplier_pan");
            String vatRegStatus = str(r.get("supplier_vat_registration_status"));
            String supplierPan = str(r.get("supplier_pan"));
            boolean nonVatDomestic = !isImport && (
                    "PAN_ONLY".equalsIgnoreCase(vatRegStatus)
                            || "NON_VAT".equalsIgnoreCase(vatRegStatus)
                            || "UNREGISTERED".equalsIgnoreCase(vatRegStatus)
                            || (hasSupplierMeta && (supplierPan == null || supplierPan.isBlank())
                                && !"VAT_REGISTERED".equalsIgnoreCase(vatRegStatus)
                                && !"VAT".equalsIgnoreCase(vatRegStatus))
            );

            int lineCount = r.get("line_count") != null ? ((Number) r.get("line_count")).intValue() : 0;
            BigDecimal taxable;
            BigDecimal tax;
            if (nonVatDomestic) {
                taxable = BigDecimal.ZERO;
                tax = BigDecimal.ZERO;
            } else if (lineCount > 0) {
                BigDecimal verifiedLineTax = bd(r.get("verified_line_tax"));
                if (verifiedLineTax.signum() > 0) {
                    tax = verifiedLineTax;
                    if (isImport) {
                        BigDecimal importBase = r.get("import_taxable_base") != null
                                ? bd(r.get("import_taxable_base"))
                                : BigDecimal.ZERO;
                        taxable = importBase.signum() > 0 ? importBase : bd(r.get("verified_line_taxable"));
                    } else {
                        taxable = bd(r.get("verified_line_taxable"));
                    }
                } else {
                    taxable = BigDecimal.ZERO;
                    tax = BigDecimal.ZERO;
                }
            } else {
                if (headerTax.signum() > 0) {
                    tax = headerTax;
                    if (isImport) {
                        BigDecimal importBase = r.get("import_taxable_base") != null
                                ? bd(r.get("import_taxable_base"))
                                : subtotal;
                        taxable = importBase.signum() > 0 ? importBase : subtotal;
                    } else {
                        taxable = subtotal;
                    }
                } else {
                    taxable = BigDecimal.ZERO;
                    tax = BigDecimal.ZERO;
                }
            }

            if (isImport) {
                acc.importPurchasesTotal = acc.importPurchasesTotal.add(total);
                acc.importPurchasesTaxable = acc.importPurchasesTaxable.add(taxable);
                if (tax.signum() <= 0) {
                    acc.taxExemptPurchases = acc.taxExemptPurchases.add(total);
                }
            } else {
                BigDecimal exempt = tax.signum() > 0
                        ? total.subtract(taxable).subtract(tax).max(BigDecimal.ZERO)
                        : total;
                acc.totalLocalPurchases = acc.totalLocalPurchases.add(total);
                acc.taxExemptPurchases = acc.taxExemptPurchases.add(exempt);
                acc.taxableLocalPurchases = acc.taxableLocalPurchases.add(taxable);
            }
            acc.totalEligibleInputVat = acc.totalEligibleInputVat.add(tax);
        }

        try {
            StringBuilder pretSql = new StringBuilder(
                    "SELECT tax_amount, return_date FROM purchase_returns WHERE tenant_id = ? AND company_id = ? AND status = 'POSTED' AND fiscal_year_id = ?");
            List<Object> pretParams = new ArrayList<>();
            pretParams.add(tenantId);
            pretParams.add(companyId);
            pretParams.add(fiscalYearId);
            if (branchId != null) {
                pretSql.append(" AND (branch_id IS NULL OR branch_id = ?)");
                pretParams.add(branchId);
            }
            List<Map<String, Object>> pret = jdbc.queryForList(pretSql.toString(), pretParams.toArray());
            for (Map<String, Object> r : pret) {
                LocalDate d = toLocalDate(r.get("return_date"));
                if (d == null) continue;
                NepaliDate nd;
                try { nd = NepaliDateConverter.fromAd(d); } catch (Exception e) { continue; }
                accumulators[nd.month()].lessPurchaseReturnVat =
                        accumulators[nd.month()].lessPurchaseReturnVat.add(bd(r.get("tax_amount")));
            }
        } catch (Exception ignored) {
        }

        Map<Integer, VatReturnResponse> result = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) {
            result.put(m, accumulators[m].toResponse(companyId, fiscalYearId, m));
        }
        return result;
    }

    private static VatReturnResponse emptyResponse(Long companyId, Long fiscalYearId, int nepaliMonth) {
        return new MonthlyAccumulator().toResponse(companyId, fiscalYearId, nepaliMonth);
    }

    private static final class MonthlyAccumulator {
        BigDecimal totalSales = BigDecimal.ZERO;
        BigDecimal taxExemptSales = BigDecimal.ZERO;
        BigDecimal zeroRatedExports = BigDecimal.ZERO;
        BigDecimal taxableSales = BigDecimal.ZERO;
        BigDecimal outputVat = BigDecimal.ZERO;
        BigDecimal lessSalesReturnVat = BigDecimal.ZERO;
        BigDecimal totalLocalPurchases = BigDecimal.ZERO;
        BigDecimal taxExemptPurchases = BigDecimal.ZERO;
        BigDecimal taxableLocalPurchases = BigDecimal.ZERO;
        BigDecimal importPurchasesTaxable = BigDecimal.ZERO;
        BigDecimal importPurchasesTotal = BigDecimal.ZERO;
        BigDecimal capitalGoodsPurchases = BigDecimal.ZERO;
        BigDecimal totalEligibleInputVat = BigDecimal.ZERO;
        BigDecimal lessPurchaseReturnVat = BigDecimal.ZERO;

        VatReturnResponse toResponse(Long companyId, Long fiscalYearId, int nepaliMonth) {
            BigDecimal netOutputVat = outputVat.subtract(lessSalesReturnVat);
            BigDecimal netEligibleInputVat = totalEligibleInputVat.subtract(lessPurchaseReturnVat);
            BigDecimal previousCredit = BigDecimal.ZERO;
            BigDecimal netVatPayable = netOutputVat.subtract(netEligibleInputVat).subtract(previousCredit);
            BigDecimal carriedForward = BigDecimal.ZERO;
            BigDecimal payableToGoN = BigDecimal.ZERO;
            if (netVatPayable.compareTo(BigDecimal.ZERO) >= 0) {
                payableToGoN = netVatPayable;
            } else {
                carriedForward = netVatPayable.abs();
            }

            return new VatReturnResponse(
                    companyId, fiscalYearId, nepaliMonth,
                    totalSales, taxExemptSales, zeroRatedExports, taxableSales, outputVat, lessSalesReturnVat, netOutputVat,
                    totalLocalPurchases, taxExemptPurchases, taxableLocalPurchases, importPurchasesTaxable, capitalGoodsPurchases,
                    totalEligibleInputVat, lessPurchaseReturnVat, netEligibleInputVat,
                    previousCredit, payableToGoN, carriedForward,
                    importPurchasesTotal
            );
        }
    }

    @Override
    public byte[] exportPdf(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth) {
        VatReturnResponse r = compute(tenantId, companyId, fiscalYearId, nepaliMonth);
        StringBuilder sb = new StringBuilder();
        sb.append("%PDF-1.4\n");
        sb.append("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
        sb.append("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");
        sb.append("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n");
        StringBuilder content = new StringBuilder();
        content.append("BT /F1 12 Tf 50 750 Td\n");
        String[] lines = new String[] {
                "VAT Return - Annex 10",
                "Company: " + companyId + "  FiscalYear: " + fiscalYearId + "  Month: " + nepaliMonth,
                "Total Sales: " + r.totalSales(),
                "Taxable Sales: " + r.taxableSales(),
                "Output VAT: " + r.outputVatCollected(),
                "Net Output VAT: " + r.netOutputVatPayable(),
                "Total Purchases: " + r.totalLocalPurchases(),
                "Input VAT: " + r.totalEligibleInputVat(),
                "Net Input VAT: " + r.netEligibleInputVat(),
                "Net VAT Payable to GoN: " + r.netVatPayableToGoN(),
                "Net VAT Carried Forward: " + r.netVatCarriedForward()
        };
        for (String line : lines) {
            content.append("(").append(line.replace("(", "\\(").replace(")", "\\)")).append(") Tj T*\n");
        }
        content.append("ET\n");
        String stream = content.toString();
        sb.append("4 0 obj\n<< /Length ").append(stream.length()).append(" >>\nstream\n").append(stream).append("endstream\nendobj\n");
        sb.append("5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n");
        sb.append("xref\n0 6\n0000000000 65535 f \n");
        sb.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n0\n%%EOF\n");
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private static BigDecimal bd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal) return (BigDecimal) o;
        if (o instanceof Number) return new BigDecimal(((Number) o).toString());
        try { return new BigDecimal(o.toString()); } catch (Exception e) { return BigDecimal.ZERO; }
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    private static LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDate) return (LocalDate) o;
        if (o instanceof Date) return ((Date) o).toLocalDate();
        if (o instanceof java.sql.Timestamp) return ((java.sql.Timestamp) o).toLocalDateTime().toLocalDate();
        try { return LocalDate.parse(o.toString().substring(0, 10)); } catch (Exception e) { return null; }
    }
}
