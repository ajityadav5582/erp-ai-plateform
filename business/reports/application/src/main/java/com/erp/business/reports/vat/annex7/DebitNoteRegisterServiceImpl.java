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
        String companyName = "Company";
        String companyPan = "—";
        try {
            List<Map<String, Object>> comp = jdbc.queryForList(
                    "SELECT company_name, pan_number FROM companies WHERE company_id = ? AND tenant_id = ?",
                    companyId, tenantId);
            if (!comp.isEmpty()) {
                companyName = str(comp.get(0).get("company_name"));
                companyPan = str(comp.get(0).get("pan_number"));
            }
        } catch (Exception e) {
            log.warn("Could not load company info for Annex 7: {}", e.getMessage());
        }

        String fiscalYearCode = "All";
        if (fiscalYearId != null) {
            try {
                List<Map<String, Object>> fy = jdbc.queryForList(
                        "SELECT code FROM company_fiscal_years WHERE id = ? AND tenant_id = ?",
                        fiscalYearId, tenantId);
                if (!fy.isEmpty()) {
                    fiscalYearCode = str(fy.get(0).get("code"));
                }
            } catch (Exception ignored) {}
        }

        StringBuilder sql = new StringBuilder("""
            SELECT pr.id, pr.debit_note_number, pr.return_date, pr.return_date_np,
                   pr.invoice_number, pr.supplier_name, pr.supplier_pan_number,
                   pr.subtotal_amount, pr.tax_amount, pr.total_amount, pr.reason, pr.status,
                   prl.item_name, prl.return_quantity, prl.uom_code, prl.tax_category, prl.unit_price
            FROM purchase_returns pr
            LEFT JOIN purchase_return_lines prl ON pr.id = prl.purchase_return_id
            WHERE pr.tenant_id = ? AND pr.company_id = ? AND pr.status != 'CANCELLED'
        """);

        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);

        if (fiscalYearId != null) {
            sql.append(" AND pr.fiscal_year_id = ?");
            params.add(fiscalYearId);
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
            boolean isTaxable = "TAXABLE".equalsIgnoreCase(taxCat) || (taxCat == null && docTax.signum() > 0);
            if (!isTaxable) {
                lineExempt = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                lineTotal = lineExempt;
            } else {
                lineTaxable = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                lineVat = lineTaxable.multiply(new BigDecimal("0.13")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                lineTotal = lineTaxable.add(lineVat);
            }

            // If line breakdown isn't present, fall back to aggregate document amounts
            if (lineTotal.signum() == 0 && r.get("item_name") == null) {
                lineTaxable = bd(r.get("subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                lineVat = bd(r.get("tax_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                lineTotal = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            }

            totalTaxable = totalTaxable.add(lineTaxable);
            totalExempt = totalExempt.add(lineExempt);
            totalVat = totalVat.add(lineVat);
            grandTotal = grandTotal.add(lineTotal);

            entries.add(new Annex7DebitNoteResponse.DebitNoteRow(
                    (Long) r.get("id"),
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
        try {
            return LocalDate.parse(val.toString().trim().substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }
}

