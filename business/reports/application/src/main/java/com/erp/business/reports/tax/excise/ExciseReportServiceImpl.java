package com.erp.business.reports.tax.excise;

import com.erp.platform.common.nepali.date.BsCalendarData;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes monthly Nepal IRD self-release Excise Duty reports:
 * Schedule 4ग (Purchase Register), Schedule 4घ (Sales Register),
 * and Schedule 4ङ (Excise Return Worksheet).
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExciseReportServiceImpl implements ExciseReportService {

    private final JdbcTemplate jdbc;

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    private record PeriodWindow(int bsYear, int bsMonth, LocalDate startDate, LocalDate endDate, String monthName) {
    }

    @Override
    public ExciseReturnWorksheetResponse getWorksheet(Long tenantId, Long companyId, Long fiscalYearId,
                                                      Integer bsYear, int bsMonth, Long branchId) {
        PeriodWindow period = resolvePeriod(tenantId, companyId, fiscalYearId, bsYear, bsMonth);

        String companyName = "Company";
        String panNumber = "—";
        boolean exciseEnabled = false;
        String exciseLicenseNo = null;
        try {
            List<Map<String, Object>> compRows = jdbc.queryForList(
                    "SELECT company_name, pan_number, excise_enabled, excise_license_no "
                            + "FROM public.companies WHERE id = ? AND tenant_id = ?",
                    companyId, tenantId);
            if (!compRows.isEmpty()) {
                Map<String, Object> c = compRows.get(0);
                companyName = str(c.get("company_name"), "Company");
                panNumber = str(c.get("pan_number"), "—");
                exciseEnabled = bool(c.get("excise_enabled"));
                exciseLicenseNo = strNullable(c.get("excise_license_no"));
            }
        } catch (Exception e) {
            log.warn("Could not load company excise metadata for company {}: {}", companyId, e.getMessage());
        }

        ExciseSalesRegisterResponse sales = getSalesRegister(
                tenantId, companyId, fiscalYearId, period.bsYear(), period.bsMonth(), branchId);
        ExcisePurchaseRegisterResponse purchases = getPurchaseRegister(
                tenantId, companyId, fiscalYearId, period.bsYear(), period.bsMonth(), branchId);

        BigDecimal creditBroughtForward = computeCreditBroughtForward(
                tenantId, companyId, fiscalYearId, period.startDate(), branchId);
        BigDecimal totalAvailableCredit = purchases.totalClaimableCredit().add(creditBroughtForward)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal outputDebit = sales.totalExciseDebit();
        BigDecimal netExcisePayable = outputDebit.subtract(totalAvailableCredit)
                .max(ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal creditCarriedForward = totalAvailableCredit.subtract(outputDebit)
                .max(ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new ExciseReturnWorksheetResponse(
                companyId,
                companyName,
                panNumber,
                exciseEnabled,
                exciseLicenseNo,
                period.bsYear(),
                period.bsMonth(),
                period.monthName(),
                period.startDate(),
                period.endDate(),
                sales.totalExcisableValue(),
                outputDebit,
                sales.totalExportValue(),
                purchases.totalPurchaseValue(),
                purchases.totalClaimableCredit(),
                purchases.totalCapitalizedExcise(),
                creditBroughtForward,
                totalAvailableCredit,
                netExcisePayable,
                creditCarriedForward
        );
    }

    @Override
    public ExciseSalesRegisterResponse getSalesRegister(Long tenantId, Long companyId, Long fiscalYearId,
                                                        Integer bsYear, int bsMonth, Long branchId) {
        PeriodWindow period = resolvePeriod(tenantId, companyId, fiscalYearId, bsYear, bsMonth);

        StringBuilder sql = new StringBuilder("""
                SELECT si.id AS invoice_id,
                       si.invoice_number,
                       si.invoice_date,
                       si.invoice_date_np,
                       si.customer_name,
                       si.customer_pan_number,
                       si.vat_amount,
                       si.total_amount,
                       sil.line_amount,
                       sil.excise_amount,
                       sil.vat_type
                FROM public.sales_invoices si
                JOIN public.sales_invoice_lines sil ON sil.sales_invoice_id = si.id
                WHERE si.tenant_id = ?
                  AND si.company_id = ?
                  AND si.status NOT IN ('DRAFT', 'CANCELLED')
                  AND si.invoice_date >= ?
                  AND si.invoice_date <= ?
                  AND (sil.excise_amount > 0 OR si.excise_amount > 0 OR sil.vat_type = 'EXPORT')
                """);
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);
        params.add(Date.valueOf(period.startDate()));
        params.add(Date.valueOf(period.endDate()));
        if (fiscalYearId != null) {
            sql.append(" AND si.fiscal_year_id = ?");
            params.add(fiscalYearId);
        }
        if (branchId != null) {
            sql.append(" AND si.branch_id = ?");
            params.add(branchId);
        }
        sql.append(" ORDER BY si.invoice_date ASC, si.id ASC, sil.line_number ASC");

        Map<Long, SalesInvoiceAccumulator> grouped = new LinkedHashMap<>();
        List<Map<String, Object>> queryRows = jdbc.queryForList(sql.toString(), params.toArray());
        for (Map<String, Object> r : queryRows) {
            Long invoiceId = toLong(r.get("invoice_id"));
            if (invoiceId == null) continue;
            SalesInvoiceAccumulator acc = grouped.computeIfAbsent(invoiceId, id -> new SalesInvoiceAccumulator(
                    id,
                    str(r.get("invoice_number"), ""),
                    toLocalDate(r.get("invoice_date")),
                    strNullable(r.get("invoice_date_np")),
                    str(r.get("customer_name"), "Customer"),
                    str(r.get("customer_pan_number"), ""),
                    bd(r.get("vat_amount")),
                    bd(r.get("total_amount"))
            ));
            String vatType = str(r.get("vat_type"), "TAXABLE");
            BigDecimal lineNet = bd(r.get("line_amount"));
            BigDecimal lineExcise = bd(r.get("excise_amount"));
            if ("EXPORT".equalsIgnoreCase(vatType)) {
                acc.exportSale = true;
                acc.exportValue = acc.exportValue.add(lineNet);
            } else if (!"ZERO_RATED".equalsIgnoreCase(vatType) && lineExcise.signum() > 0) {
                acc.excisableValue = acc.excisableValue.add(lineNet);
                acc.exciseAmount = acc.exciseAmount.add(lineExcise);
            }
        }

        List<ExciseSalesRegisterResponse.Row> rows = new ArrayList<>();
        BigDecimal totalExcisable = ZERO;
        BigDecimal totalExport = ZERO;
        BigDecimal totalExcise = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal grandTotal = ZERO;

        for (SalesInvoiceAccumulator acc : grouped.values()) {
            BigDecimal excisableVal = acc.excisableValue.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal exportVal = acc.exportValue.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal exciseVal = acc.exciseAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            String dateNp = acc.invoiceDateNp != null && !acc.invoiceDateNp.isBlank()
                    ? acc.invoiceDateNp
                    : formatBsDate(acc.invoiceDateAd);

            rows.add(new ExciseSalesRegisterResponse.Row(
                    acc.invoiceId,
                    acc.invoiceNumber,
                    acc.invoiceDateAd,
                    dateNp,
                    acc.buyerName,
                    acc.buyerPan,
                    acc.exportSale,
                    excisableVal,
                    exportVal,
                    exciseVal,
                    acc.vatAmount,
                    acc.totalAmount
            ));
            totalExcisable = totalExcisable.add(excisableVal);
            totalExport = totalExport.add(exportVal);
            totalExcise = totalExcise.add(exciseVal);
            totalVat = totalVat.add(acc.vatAmount);
            grandTotal = grandTotal.add(acc.totalAmount);
        }

        return new ExciseSalesRegisterResponse(
                period.bsYear(),
                period.bsMonth(),
                period.monthName(),
                period.startDate(),
                period.endDate(),
                totalExcisable.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalExport.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalExcise.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalVat.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grandTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                rows
        );
    }

    @Override
    public ExcisePurchaseRegisterResponse getPurchaseRegister(Long tenantId, Long companyId, Long fiscalYearId,
                                                              Integer bsYear, int bsMonth, Long branchId) {
        PeriodWindow period = resolvePeriod(tenantId, companyId, fiscalYearId, bsYear, bsMonth);

        StringBuilder sql = new StringBuilder("""
                SELECT pi.id AS invoice_id,
                       pi.invoice_number,
                       pi.invoice_date,
                       pi.supplier_name,
                       pi.supplier_tax_id,
                       pil.item_code,
                       pil.item_name,
                       pil.line_amount,
                       pil.excise_amount,
                       pil.excise_claim_back
                FROM public.purchase_invoices pi
                JOIN public.purchase_invoice_lines pil ON pil.purchase_invoice_id = pi.id
                WHERE pi.tenant_id = ?
                  AND pi.company_id = ?
                  AND pi.status != 'CANCELLED'
                  AND pi.invoice_date >= ?
                  AND pi.invoice_date <= ?
                  AND pil.excise_amount > 0
                """);
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);
        params.add(Date.valueOf(period.startDate()));
        params.add(Date.valueOf(period.endDate()));
        if (fiscalYearId != null) {
            sql.append(" AND pi.fiscal_year_id = ?");
            params.add(fiscalYearId);
        }
        if (branchId != null) {
            sql.append(" AND pi.branch_id = ?");
            params.add(branchId);
        }
        sql.append(" ORDER BY pi.invoice_date ASC, pi.id ASC, pil.line_number ASC");

        List<ExcisePurchaseRegisterResponse.Row> rows = new ArrayList<>();
        BigDecimal totalPurchaseValue = ZERO;
        BigDecimal totalExcise = ZERO;
        BigDecimal totalClaimable = ZERO;
        BigDecimal totalCapitalized = ZERO;

        List<Map<String, Object>> queryRows = jdbc.queryForList(sql.toString(), params.toArray());
        for (Map<String, Object> r : queryRows) {
            LocalDate dateAd = toLocalDate(r.get("invoice_date"));
            BigDecimal lineVal = bd(r.get("line_amount"));
            BigDecimal excise = bd(r.get("excise_amount"));
            boolean claimBack = bool(r.get("excise_claim_back"));
            BigDecimal claimable = claimBack ? excise : ZERO;
            BigDecimal capitalized = claimBack ? ZERO : excise;

            rows.add(new ExcisePurchaseRegisterResponse.Row(
                    toLong(r.get("invoice_id")),
                    str(r.get("invoice_number"), ""),
                    dateAd,
                    formatBsDate(dateAd),
                    str(r.get("supplier_name"), "Supplier"),
                    str(r.get("supplier_tax_id"), ""),
                    str(r.get("item_code"), ""),
                    str(r.get("item_name"), ""),
                    lineVal,
                    excise,
                    claimBack,
                    claimable,
                    capitalized
            ));
            totalPurchaseValue = totalPurchaseValue.add(lineVal);
            totalExcise = totalExcise.add(excise);
            totalClaimable = totalClaimable.add(claimable);
            totalCapitalized = totalCapitalized.add(capitalized);
        }

        return new ExcisePurchaseRegisterResponse(
                period.bsYear(),
                period.bsMonth(),
                period.monthName(),
                period.startDate(),
                period.endDate(),
                totalPurchaseValue.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalExcise.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalClaimable.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalCapitalized.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                rows
        );
    }

    private BigDecimal computeCreditBroughtForward(Long tenantId, Long companyId, Long fiscalYearId,
                                                   LocalDate currentPeriodStart, Long branchId) {
        StringBuilder purchaseSql = new StringBuilder("""
                SELECT COALESCE(SUM(pil.excise_amount), 0) AS total_credit
                FROM public.purchase_invoices pi
                JOIN public.purchase_invoice_lines pil ON pil.purchase_invoice_id = pi.id
                WHERE pi.tenant_id = ?
                  AND pi.company_id = ?
                  AND pi.status != 'CANCELLED'
                  AND pi.invoice_date < ?
                  AND pil.excise_claim_back = TRUE
                """);
        List<Object> pParams = new ArrayList<>();
        pParams.add(tenantId);
        pParams.add(companyId);
        pParams.add(Date.valueOf(currentPeriodStart));
        if (fiscalYearId != null) {
            purchaseSql.append(" AND pi.fiscal_year_id = ?");
            pParams.add(fiscalYearId);
        }
        if (branchId != null) {
            purchaseSql.append(" AND pi.branch_id = ?");
            pParams.add(branchId);
        }

        StringBuilder salesSql = new StringBuilder("""
                SELECT COALESCE(SUM(sil.excise_amount), 0) AS total_debit
                FROM public.sales_invoices si
                JOIN public.sales_invoice_lines sil ON sil.sales_invoice_id = si.id
                WHERE si.tenant_id = ?
                  AND si.company_id = ?
                  AND si.status NOT IN ('DRAFT', 'CANCELLED')
                  AND si.invoice_date < ?
                  AND COALESCE(sil.vat_type, 'TAXABLE') NOT IN ('EXPORT', 'ZERO_RATED')
                """);
        List<Object> sParams = new ArrayList<>();
        sParams.add(tenantId);
        sParams.add(companyId);
        sParams.add(Date.valueOf(currentPeriodStart));
        if (fiscalYearId != null) {
            salesSql.append(" AND si.fiscal_year_id = ?");
            sParams.add(fiscalYearId);
        }
        if (branchId != null) {
            salesSql.append(" AND si.branch_id = ?");
            sParams.add(branchId);
        }

        BigDecimal priorCredit = ZERO;
        BigDecimal priorDebit = ZERO;
        try {
            BigDecimal val = jdbc.queryForObject(purchaseSql.toString(), BigDecimal.class, pParams.toArray());
            if (val != null) priorCredit = val;
        } catch (Exception ignored) {
        }
        try {
            BigDecimal val = jdbc.queryForObject(salesSql.toString(), BigDecimal.class, sParams.toArray());
            if (val != null) priorDebit = val;
        } catch (Exception ignored) {
        }
        return priorCredit.subtract(priorDebit).max(ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private PeriodWindow resolvePeriod(Long tenantId, Long companyId, Long fiscalYearId,
                                       Integer bsYear, int bsMonth) {
        if (bsMonth < 1 || bsMonth > 12) {
            throw new IllegalArgumentException("BS month must be between 1 and 12.");
        }
        int resolvedYear = bsYear != null ? bsYear : resolveBsYear(tenantId, companyId, fiscalYearId, bsMonth);
        LocalDate start = NepaliDate.of(resolvedYear, bsMonth, 1).toAdDate();
        int days = BsCalendarData.daysInMonth(resolvedYear, bsMonth);
        LocalDate end = NepaliDate.of(resolvedYear, bsMonth, days).toAdDate();
        return new PeriodWindow(resolvedYear, bsMonth, start, end, NEPALI_MONTH_NAMES[bsMonth]);
    }

    private int resolveBsYear(Long tenantId, Long companyId, Long fiscalYearId, int bsMonth) {
        if (fiscalYearId != null) {
            try {
                List<Map<String, Object>> fyRows = jdbc.queryForList(
                        "SELECT start_date_ad FROM public.company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                        fiscalYearId, companyId, tenantId);
                if (!fyRows.isEmpty()) {
                    LocalDate startAd = toLocalDate(fyRows.get(0).get("start_date_ad"));
                    if (startAd != null) {
                        NepaliDate bsStart = NepaliDateConverter.fromAd(startAd);
                        return bsMonth >= 4 ? bsStart.year() : bsStart.year() + 1;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return NepaliDateConverter.fromAd(LocalDate.now()).year();
    }

    private String formatBsDate(LocalDate date) {
        if (date == null) return "";
        try {
            NepaliDate nd = NepaliDateConverter.fromAd(date);
            return String.format("%04d-%02d-%02d", nd.year(), nd.month(), nd.day());
        } catch (Exception e) {
            return "";
        }
    }

    private static BigDecimal bd(Object o) {
        if (o == null) return ZERO;
        if (o instanceof BigDecimal b) return b.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        return new BigDecimal(o.toString()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static Long toLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        return Long.parseLong(o.toString());
    }

    private static LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        if (o instanceof Date d) return d.toLocalDate();
        if (o instanceof LocalDate ld) return ld;
        return LocalDate.parse(o.toString().substring(0, 10));
    }

    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        if (o instanceof Number n) return n.intValue() != 0;
        return o != null && Boolean.parseBoolean(o.toString());
    }

    private static String str(Object o, String fallback) {
        return o == null ? fallback : o.toString();
    }

    private static String strNullable(Object o) {
        return o == null ? null : o.toString();
    }

    private static final class SalesInvoiceAccumulator {
        final Long invoiceId;
        final String invoiceNumber;
        final LocalDate invoiceDateAd;
        final String invoiceDateNp;
        final String buyerName;
        final String buyerPan;
        final BigDecimal vatAmount;
        final BigDecimal totalAmount;
        boolean exportSale = false;
        BigDecimal excisableValue = BigDecimal.ZERO;
        BigDecimal exportValue = BigDecimal.ZERO;
        BigDecimal exciseAmount = BigDecimal.ZERO;

        SalesInvoiceAccumulator(Long invoiceId, String invoiceNumber, LocalDate invoiceDateAd, String invoiceDateNp,
                                String buyerName, String buyerPan, BigDecimal vatAmount, BigDecimal totalAmount) {
            this.invoiceId = invoiceId;
            this.invoiceNumber = invoiceNumber;
            this.invoiceDateAd = invoiceDateAd;
            this.invoiceDateNp = invoiceDateNp;
            this.buyerName = buyerName;
            this.buyerPan = buyerPan;
            this.vatAmount = vatAmount;
            this.totalAmount = totalAmount;
        }
    }
}
