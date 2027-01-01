package com.erp.business.reports.vat.annex8;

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
import java.util.List;
import java.util.Map;

@Service("vatAnnex8PurchaseBookServiceImpl")
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PurchaseBookServiceImpl implements PurchaseBookService {

    private final JdbcTemplate jdbc;

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    @Override
    public Annex8PurchaseBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth) {
        return generateReport(tenantId, companyId, fiscalYearId, nepaliMonth, null);
    }

    @Override
    public Annex8PurchaseBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        String companyName = "Company";
        String companyPan = "—";
        List<Map<String, Object>> comp = jdbc.queryForList(
                "SELECT company_name, pan_number FROM companies WHERE id = ? AND tenant_id = ?",
                companyId, tenantId);
        if (!comp.isEmpty()) {
            companyName = str(comp.get(0).get("company_name"));
            String rawPan = str(comp.get(0).get("pan_number"));
            if (!rawPan.isEmpty()) {
                companyPan = rawPan;
            }
        }

        String fiscalYearCode = "All";
        if (fiscalYearId != null) {
            List<Map<String, Object>> fy = jdbc.queryForList(
                    "SELECT code FROM company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                    fiscalYearId, companyId, tenantId);
            if (!fy.isEmpty()) {
                String code = str(fy.get(0).get("code"));
                if (!code.isEmpty()) {
                    fiscalYearCode = code;
                }
            }
        }

        List<Annex8PurchaseBookResponse.PurchaseBookRow> entries = new ArrayList<>();
        BigDecimal totalTaxable = ZERO;
        BigDecimal totalExempt = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal grandTotal = ZERO;

        try {
            StringBuilder sql = new StringBuilder("""
                SELECT pi.id, pi.invoice_number, pi.invoice_date,
                       pi.supplier_name,
                       COALESCE(NULLIF(BTRIM(pi.supplier_tax_id), ''), NULLIF(BTRIM(pi.supplier_vat_registration_number), ''),
                                NULLIF(BTRIM(s.tax_id), ''), NULLIF(BTRIM(s.vat_registration_number), '')) AS supplier_vat_number,
                       COALESCE(NULLIF(BTRIM(pi.supplier_vat_registration_status), ''), NULLIF(BTRIM(s.vat_registration_status), '')) AS supplier_vat_registration_status,
                       pi.subtotal_amount, pi.tax_amount, pi.total_amount,
                       pi.status, pi.branch_id,
                       pi.is_import, pi.customs_declaration_no,
                       (SELECT COUNT(*) FROM purchase_invoice_lines pil WHERE pil.purchase_invoice_id = pi.id) AS line_count,
                       (SELECT COALESCE(SUM(pil.taxable_amount), 0) FROM purchase_invoice_lines pil
                        WHERE pil.purchase_invoice_id = pi.id AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS verified_line_taxable,
                       (SELECT COALESCE(SUM(pil.tax_amount), 0) FROM purchase_invoice_lines pil
                        WHERE pil.purchase_invoice_id = pi.id AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS verified_line_tax,
                       (SELECT COALESCE(SUM(COALESCE(pil.customs_value, pil.line_amount)
                               + COALESCE(pil.customs_duty, 0) + COALESCE(pil.excise_amount, 0)), pi.subtotal_amount)
                        FROM purchase_invoice_lines pil
                        WHERE pil.purchase_invoice_id = pi.id AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS import_taxable_base
                FROM purchase_invoices pi
                LEFT JOIN suppliers s ON s.id = pi.supplier_id AND s.tenant_id = pi.tenant_id
                WHERE pi.tenant_id = ? AND pi.company_id = ? AND pi.status NOT IN ('CANCELLED', 'DRAFT')
            """);

            List<Object> params = new ArrayList<>();
            params.add(tenantId);
            params.add(companyId);

            if (fiscalYearId != null) {
                sql.append(" AND pi.fiscal_year_id = ?");
                params.add(fiscalYearId);
            }
            if (branchId != null) {
                sql.append(" AND pi.branch_id = ?");
                params.add(branchId);
            }

            sql.append(" ORDER BY pi.invoice_date ASC, pi.id ASC");

            List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
            for (Map<String, Object> r : rows) {
                LocalDate invoiceDate = toLocalDate(r.get("invoice_date"));
                String invoiceDateNp = "";
                if (invoiceDate != null) {
                    try {
                        invoiceDateNp = NepaliDateConverter.format(invoiceDate);
                    } catch (Exception ignored) {}
                }

                if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && invoiceDate != null) {
                    try {
                        NepaliDate nd = NepaliDateConverter.fromAd(invoiceDate);
                        if (nd.month() != nepaliMonth) continue;
                    } catch (Exception ignored) {
                        continue;
                    }
                }

                BigDecimal subtotal = bd(r.get("subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal headerVat = bd(r.get("tax_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal total = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                boolean isImport = Boolean.TRUE.equals(r.get("is_import"))
                        || "true".equalsIgnoreCase(String.valueOf(r.get("is_import")));
                String customsDeclNo = str(r.get("customs_declaration_no"));
                String supplierPan = str(r.get("supplier_vat_number"));
                boolean hasSupplierMeta = r.containsKey("supplier_vat_registration_status");
                String vatRegStatus = str(r.get("supplier_vat_registration_status"));
                boolean nonVatDomestic = !isImport && (
                        "PAN_ONLY".equalsIgnoreCase(vatRegStatus)
                                || "NON_VAT".equalsIgnoreCase(vatRegStatus)
                                || "UNREGISTERED".equalsIgnoreCase(vatRegStatus)
                                || (hasSupplierMeta && supplierPan.isEmpty()
                                    && !"VAT_REGISTERED".equalsIgnoreCase(vatRegStatus)
                                    && !"VAT".equalsIgnoreCase(vatRegStatus))
                );

                int lineCount = r.get("line_count") != null ? ((Number) r.get("line_count")).intValue() : 0;
                BigDecimal taxable;
                BigDecimal vat;

                if (nonVatDomestic) {
                    taxable = ZERO;
                    vat = ZERO;
                } else if (lineCount > 0) {
                    BigDecimal verifiedVat = bd(r.get("verified_line_tax")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    if (verifiedVat.signum() > 0) {
                        vat = verifiedVat;
                        if (isImport && r.get("import_taxable_base") != null) {
                            BigDecimal base = bd(r.get("import_taxable_base")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                            taxable = base.signum() > 0
                                    ? base
                                    : bd(r.get("verified_line_taxable")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                        } else {
                            taxable = bd(r.get("verified_line_taxable")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                        }
                    } else {
                        taxable = ZERO;
                        vat = ZERO;
                    }
                } else if (headerVat.signum() > 0) {
                    vat = headerVat;
                    BigDecimal base = isImport && r.get("import_taxable_base") != null
                            ? bd(r.get("import_taxable_base")).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                            : subtotal;
                    taxable = base.signum() > 0 ? base : subtotal;
                } else {
                    taxable = ZERO;
                    vat = ZERO;
                }

                BigDecimal exempt;
                if (vat.signum() > 0) {
                    exempt = isImport
                            ? ZERO
                            : total.subtract(taxable.add(vat)).max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                } else {
                    exempt = total;
                }

                totalTaxable = totalTaxable.add(taxable);
                totalExempt = totalExempt.add(exempt);
                totalVat = totalVat.add(vat);
                grandTotal = grandTotal.add(total);

                Long bId = r.get("branch_id") != null ? ((Number) r.get("branch_id")).longValue() : null;

                entries.add(new Annex8PurchaseBookResponse.PurchaseBookRow(
                        ((Number) r.get("id")).longValue(),
                        str(r.get("invoice_number")),
                        invoiceDate,
                        invoiceDateNp,
                        str(r.get("supplier_name")),
                        str(r.get("supplier_vat_number")),
                        taxable,
                        exempt,
                        vat,
                        total,
                        str(r.get("status")),
                        bId,
                        customsDeclNo,
                        isImport
                ));
            }
        } catch (Exception e) {
            log.error("Failed to query purchase invoices for Annex 8: {}", e.getMessage(), e);
        }

        String monthName = (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12)
                ? NEPALI_MONTH_NAMES[nepaliMonth]
                : "All Months (सबै महिना)";

        return new Annex8PurchaseBookResponse(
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

