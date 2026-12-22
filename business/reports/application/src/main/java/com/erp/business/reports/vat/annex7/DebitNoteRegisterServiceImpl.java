package com.erp.business.reports.vat.annex7;

import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DebitNoteRegisterServiceImpl implements DebitNoteRegisterService {

    private final JdbcTemplate jdbc;

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    @Override
    public Annex7DebitNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth) {
        return generateReport(tenantId, companyId, fiscalYearId, nepaliMonth, null);
    }

    @Override
    public Annex7DebitNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        String companyName = "Company";
        String companyPan = "—";
        try {
            List<Map<String, Object>> comp = jdbc.queryForList(
                    "SELECT company_name, pan_number FROM companies WHERE id = ? AND tenant_id = ?",
                    companyId, tenantId);
            if (!comp.isEmpty()) {
                companyName = str(comp.get(0).get("company_name"));
                companyPan = str(comp.get(0).get("pan_number"));
            }
        } catch (Exception e) {
            log.warn("Could not load company info for Annex 7: {}", e.getMessage());
        }

        String fiscalYearCode = "All";
        List<FiscalYearRange> companyFiscalYears = new ArrayList<>();
        if (fiscalYearId != null) {
            try {
                List<Map<String, Object>> fy = jdbc.queryForList(
                        "SELECT id, code, start_date_ad, end_date_ad FROM company_fiscal_years WHERE company_id = ? AND tenant_id = ?",
                        companyId, tenantId);
                for (Map<String, Object> fyRow : fy) {
                    Long fyRowId = fyRow.get("id") instanceof Number n ? n.longValue() : null;
                    String code = str(fyRow.get("code"));
                    if (fyRowId != null && fyRowId.equals(fiscalYearId)) {
                        fiscalYearCode = code;
                    } else if (fyRowId == null && !code.isEmpty() && "All".equals(fiscalYearCode)) {
                        fiscalYearCode = code;
                    }
                    LocalDate startAd = toLocalDate(fyRow.get("start_date_ad"));
                    LocalDate endAd = toLocalDate(fyRow.get("end_date_ad"));
                    if (fyRowId != null && startAd != null && endAd != null) {
                        companyFiscalYears.add(new FiscalYearRange(fyRowId, startAd, endAd));
                    }
                }
                if ("All".equals(fiscalYearCode)) {
                    List<Map<String, Object>> singleFy = jdbc.queryForList(
                            "SELECT code FROM company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                            fiscalYearId, companyId, tenantId);
                    if (!singleFy.isEmpty()) {
                        fiscalYearCode = str(singleFy.get(0).get("code"));
                    }
                }
            } catch (Exception ignored) {}
        }

        StringBuilder sql = new StringBuilder("""
            SELECT pr.id, pr.debit_note_number, pr.fiscal_year_id, pr.return_date, pr.return_date_np,
                   pr.invoice_number, pr.supplier_name, pr.supplier_pan_number,
                   pr.subtotal_amount, pr.tax_amount, pr.total_amount, pr.reason, pr.status,
                   prl.item_name, prl.return_quantity, prl.uom_code, prl.tax_category, prl.unit_price,
                   prl.tax_rate, prl.taxable_amount AS line_taxable_amount,
                   prl.tax_amount AS line_tax_amount, prl.subtotal_amount AS line_subtotal_amount,
                   prl.total_amount AS line_total_amount
            FROM purchase_returns pr
            LEFT JOIN purchase_return_lines prl ON pr.id = prl.purchase_return_id
            WHERE pr.tenant_id = ? AND pr.company_id = ? AND pr.status = 'POSTED'
        """);

        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);

        if (fiscalYearId != null) {
            sql.append(" AND (pr.fiscal_year_id = ? OR pr.fiscal_year_id IS NULL)");
            params.add(fiscalYearId);
        }

        if (branchId != null) {
            sql.append(" AND (pr.branch_id IS NULL OR pr.branch_id = ?)");
            params.add(branchId);
        }

        sql.append(" ORDER BY pr.return_date ASC, pr.id ASC, prl.line_number ASC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());

        BigDecimal totalTaxable = ZERO;
        BigDecimal totalExempt = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal grandTotal = ZERO;

        List<Annex7DebitNoteResponse.DebitNoteRow> entries = new ArrayList<>();

        for (Map<String, Object> r : rows) {
            LocalDate returnDate = toLocalDate(r.get("return_date"));
            Long rowFiscalYearId = r.get("fiscal_year_id") instanceof Number n ? n.longValue() : null;
            if (fiscalYearId != null && rowFiscalYearId == null && returnDate != null && !companyFiscalYears.isEmpty()) {
                Long matchedFyId = companyFiscalYears.stream()
                        .filter(range -> !returnDate.isBefore(range.startAd()) && !returnDate.isAfter(range.endAd()))
                        .map(FiscalYearRange::id)
                        .findFirst()
                        .orElse(null);
                if (matchedFyId != null && !matchedFyId.equals(fiscalYearId)) {
                    continue;
                }
            }

            String returnDateNp = str(r.get("return_date_np"));

            if (returnDate != null && (returnDateNp == null || returnDateNp.isBlank())) {
                try {
                    returnDateNp = NepaliDateConverter.format(returnDate);
                } catch (Exception ignored) {}
            }

            // Month filtering if specified
            if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && returnDate != null) {
                try {
                    NepaliDate nd = NepaliDateConverter.fromAd(returnDate);
                    if (nd.month() != nepaliMonth) {
                        continue;
                    }
                } catch (Exception e) {
                    continue;
                }
            }

            BigDecimal lineQty = bd(r.get("return_quantity"));
            BigDecimal linePrice = bd(r.get("unit_price"));
            String taxCat = str(r.get("tax_category"));

            BigDecimal lineTaxable = ZERO;
            BigDecimal lineExempt = ZERO;
            BigDecimal lineVat = ZERO;
            BigDecimal lineTotal = ZERO;

            BigDecimal docTax = bd(r.get("tax_amount"));
            BigDecimal lineTaxFromDb = bd(r.get("line_tax_amount"));
            boolean hasPersistedLineAmounts = r.get("line_subtotal_amount") != null || r.get("line_total_amount") != null;
            boolean isTaxable = "TAXABLE".equalsIgnoreCase(taxCat)
                    || (taxCat.isBlank() && (lineTaxFromDb.signum() > 0 || docTax.signum() > 0));

            if (hasPersistedLineAmounts) {
                if (!isTaxable) {
                    lineExempt = bd(r.get("line_subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = r.get("line_total_amount") != null
                            ? bd(r.get("line_total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                            : lineExempt;
                } else {
                    lineTaxable = (r.get("line_taxable_amount") != null
                            ? bd(r.get("line_taxable_amount"))
                            : bd(r.get("line_subtotal_amount"))).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineVat = lineTaxFromDb.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = r.get("line_total_amount") != null
                            ? bd(r.get("line_total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                            : lineTaxable.add(lineVat);
                }
            } else {
                if (!isTaxable) {
                    lineExempt = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = lineExempt;
                } else {
                    lineTaxable = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    BigDecimal rate = r.get("tax_rate") != null
                            ? bd(r.get("tax_rate")).divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP)
                            : new BigDecimal("0.13");
                    lineVat = lineTaxable.multiply(rate).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = lineTaxable.add(lineVat);
                }
            }

            // If line breakdown isn't present, fall back to aggregate document amounts
            if (lineTotal.signum() == 0 && r.get("item_name") == null) {
                if (docTax.signum() > 0) {
                    lineTaxable = bd(r.get("subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineVat = docTax.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                } else {
                    lineExempt = bd(r.get("subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                }
            }

            totalTaxable = totalTaxable.add(lineTaxable);
            totalExempt = totalExempt.add(lineExempt);
            totalVat = totalVat.add(lineVat);
            grandTotal = grandTotal.add(lineTotal);

            Long rowId = r.get("id") instanceof Number n ? n.longValue() : null;

            entries.add(new Annex7DebitNoteResponse.DebitNoteRow(
                    rowId,
                    str(r.get("debit_note_number")),
                    returnDate,
                    returnDateNp,
                    str(r.get("invoice_number")),
                    str(r.get("supplier_name")),
                    str(r.get("supplier_pan_number")),
                    str(r.get("item_name")),
                    str(r.get("uom_code")),
                    lineQty,
                    lineTaxable,
                    lineExempt,
                    lineVat,
                    lineTotal,
                    str(r.get("reason")),
                    str(r.get("status"))
            ));
        }

        String monthName = (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12)
                ? NEPALI_MONTH_NAMES[nepaliMonth]
                : "All Months (सबै महिना)";

        return new Annex7DebitNoteResponse(
                companyName,
                companyPan,
                fiscalYearCode,
                nepaliMonth != null ? nepaliMonth : 0,
                monthName,
                null,
                null,
                entries,
                totalTaxable,
                totalExempt,
                totalVat,
                grandTotal,
                entries.size()
        );
    }

    private static String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    private static BigDecimal bd(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal b) return b;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(val.toString().trim());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof Date d) return d.toLocalDate();
        if (val instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        try {
            return LocalDate.parse(val.toString().trim().substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }

    private record FiscalYearRange(Long id, LocalDate startAd, LocalDate endAd) {}
}

