package com.erp.business.reports.tax.tds;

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
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TdsRegisterServiceImpl implements TdsRegisterService {

    private final JdbcTemplate jdbc;

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    @Override
    public TdsRegisterResponse generateReport(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Integer nepaliMonth,
            LocalDate fromDate,
            LocalDate toDate,
            Long supplierId) {
        return generateReport(tenantId, companyId, fiscalYearId, nepaliMonth, fromDate, toDate, supplierId, null);
    }

    @Override
    public TdsRegisterResponse generateReport(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Integer nepaliMonth,
            LocalDate fromDate,
            LocalDate toDate,
            Long supplierId,
            Long branchId) {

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

        StringBuilder sql = new StringBuilder("""
            SELECT pi.id, pi.invoice_number, pi.invoice_date,
                   pi.supplier_id, pi.supplier_code, pi.supplier_name, pi.supplier_tax_id AS supplier_vat_number,
                   pi.subtotal_amount, pi.tax_amount, pi.total_amount,
                   pi.is_tds_applicable, pi.tds_rate, pi.tds_amount, pi.net_payable_amount,
                   pi.status
            FROM purchase_invoices pi
            WHERE pi.tenant_id = ? AND pi.company_id = ?
              AND (pi.is_tds_applicable = TRUE OR pi.tds_amount > 0)
              AND pi.status != 'CANCELLED'
        """);

        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);

        if (fiscalYearId != null) {
            sql.append(" AND pi.fiscal_year_id = ?");
            params.add(fiscalYearId);
        }

        if (supplierId != null) {
            sql.append(" AND pi.supplier_id = ?");
            params.add(supplierId);
        }

        if (fromDate != null) {
            sql.append(" AND pi.invoice_date >= ?");
            params.add(Date.valueOf(fromDate));
        }

        if (toDate != null) {
            sql.append(" AND pi.invoice_date <= ?");
            params.add(Date.valueOf(toDate));
        }

        if (branchId != null) {
            sql.append(" AND pi.branch_id = ?");
            params.add(branchId);
        }

        sql.append(" ORDER BY pi.invoice_date ASC, pi.id ASC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());

        BigDecimal totalTaxableBase = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal totalGross = ZERO;
        BigDecimal totalTds = ZERO;
        BigDecimal totalNetPayable = ZERO;

        Map<String, SectionSummaryAccumulator> summaryMap = new LinkedHashMap<>();
        List<TdsRegisterResponse.TdsRegisterRow> entries = new ArrayList<>();

        for (Map<String, Object> r : rows) {
            Long invId = toLong(r.get("id"));
            String invNum = str(r.get("invoice_number"));
            LocalDate invDate = toLocalDate(r.get("invoice_date"));
            if (invDate == null) {
                continue;
            }
            String invDateNp = NepaliDateConverter.format(invDate);

            // Month filtering if specified
            if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12) {
                try {
                    NepaliDate nd = NepaliDateConverter.fromAd(invDate);
                    if (nd.month() != nepaliMonth) {
                        continue;
                    }
                } catch (Exception ignored) {
                    continue;
                }
            }

            Long sId = r.get("supplier_id") != null ? ((Number) r.get("supplier_id")).longValue() : null;
            String sCode = str(r.get("supplier_code"));
            String sName = str(r.get("supplier_name"));
            String sPan = r.get("supplier_vat_number") != null ? str(r.get("supplier_vat_number")) : "—";

            BigDecimal base = dec(r.get("subtotal_amount"));
            BigDecimal vat = dec(r.get("tax_amount"));
            BigDecimal gross = dec(r.get("total_amount"));
            BigDecimal tdsRate = dec(r.get("tds_rate"));
            BigDecimal tdsAmt = dec(r.get("tds_amount"));
            BigDecimal netPay = r.get("net_payable_amount") != null ? dec(r.get("net_payable_amount")) : gross.subtract(tdsAmt);
            String status = str(r.get("status"));

            String sectionCode = resolveTdsSectionCode(tdsRate);
            String sectionName = resolveTdsSectionName(tdsRate);

            totalTaxableBase = totalTaxableBase.add(base);
            totalVat = totalVat.add(vat);
            totalGross = totalGross.add(gross);
            totalTds = totalTds.add(tdsAmt);
            totalNetPayable = totalNetPayable.add(netPay);

            // Accumulate section breakdown
            SectionSummaryAccumulator acc = summaryMap.computeIfAbsent(
                    sectionCode + "_" + tdsRate.stripTrailingZeros().toPlainString(),
                    k -> new SectionSummaryAccumulator(sectionCode, sectionName, tdsRate)
            );
            acc.totalTaxableBase = acc.totalTaxableBase.add(base);
            acc.totalTdsAmount = acc.totalTdsAmount.add(tdsAmt);
            acc.count++;

            entries.add(new TdsRegisterResponse.TdsRegisterRow(
                    invId, invNum, invDate, invDateNp,
                    sId, sCode, sName, sPan,
                    sectionName, tdsRate,
                    base, vat, gross, tdsAmt, netPay, status
            ));
        }

        // Include loan interest TDS withholdings from loan_payments (Income Tax Act §88(1))
        if (supplierId == null) {
            StringBuilder loanSql = new StringBuilder("""
                SELECT lp.id, lp.payment_number, lp.payment_date,
                       l.lender_name, l.lender_pan, l.loan_number, l.tds_rate,
                       lp.interest_amount, lp.tds_amount, lp.net_amount_paid, lp.status
                FROM loan_payments lp
                JOIN loans l ON l.id = lp.loan_id
                WHERE lp.tenant_id = ? AND lp.company_id = ?
                  AND lp.tds_amount > 0
                  AND lp.status = 'POSTED'
            """);
            List<Object> loanParams = new ArrayList<>();
            loanParams.add(tenantId);
            loanParams.add(companyId);
            if (fiscalYearId != null) {
                loanSql.append(" AND COALESCE(lp.fiscal_year_id, l.fiscal_year_id) = ?");
                loanParams.add(fiscalYearId);
            }
            if (fromDate != null) {
                loanSql.append(" AND lp.payment_date >= ?");
                loanParams.add(Date.valueOf(fromDate));
            }
            if (toDate != null) {
                loanSql.append(" AND lp.payment_date <= ?");
                loanParams.add(Date.valueOf(toDate));
            }
            if (branchId != null) {
                loanSql.append(" AND lp.branch_id = ?");
                loanParams.add(branchId);
            }
            loanSql.append(" ORDER BY lp.payment_date ASC, lp.id ASC");

            List<Map<String, Object>> loanRows = jdbc.queryForList(loanSql.toString(), loanParams.toArray());
            if (loanRows != null) {
                for (Map<String, Object> lr : loanRows) {
                    LocalDate payDate = toLocalDate(lr.get("payment_date"));
                    if (payDate == null) {
                        continue;
                    }
                    if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12) {
                        try {
                            if (NepaliDateConverter.fromAd(payDate).month() != nepaliMonth) {
                                continue;
                            }
                        } catch (Exception ignored) {
                            continue;
                        }
                    }
                    Long payId = toLong(lr.get("id"));
                    String payNum = str(lr.get("payment_number"));
                    String payDateNp = NepaliDateConverter.format(payDate);
                    String lenderName = str(lr.get("lender_name"));
                    String rawPan = str(lr.get("lender_pan"));
                    String lenderPan = rawPan.isEmpty() ? "—" : rawPan;
                    String loanNum = str(lr.get("loan_number"));
                    BigDecimal tdsRate = dec(lr.get("tds_rate"));
                    BigDecimal interestAmt = dec(lr.get("interest_amount"));
                    BigDecimal tdsAmt = dec(lr.get("tds_amount"));
                    BigDecimal netPay = interestAmt.subtract(tdsAmt);
                    String status = str(lr.get("status"));

                    String sectionCode = "SEC_88_INTEREST";
                    String sectionName = "Sec 88(1) - Interest on Loan (ऋण ब्याज कर कट्टी)";

                    totalTaxableBase = totalTaxableBase.add(interestAmt);
                    totalGross = totalGross.add(interestAmt);
                    totalTds = totalTds.add(tdsAmt);
                    totalNetPayable = totalNetPayable.add(netPay);

                    SectionSummaryAccumulator acc = summaryMap.computeIfAbsent(
                            sectionCode + "_" + tdsRate.stripTrailingZeros().toPlainString(),
                            k -> new SectionSummaryAccumulator(sectionCode, sectionName, tdsRate)
                    );
                    acc.totalTaxableBase = acc.totalTaxableBase.add(interestAmt);
                    acc.totalTdsAmount = acc.totalTdsAmount.add(tdsAmt);
                    acc.count++;

                    entries.add(new TdsRegisterResponse.TdsRegisterRow(
                            payId, payNum, payDate, payDateNp,
                            null, loanNum, lenderName, lenderPan,
                            sectionName, tdsRate,
                            interestAmt, ZERO, interestAmt, tdsAmt, netPay, status
                    ));
                }
            }

            // Include Salary TDS / 1% SST withholdings from payroll_run_items (Income Tax Act §87)
            StringBuilder payrollSql = new StringBuilder("""
                SELECT pri.id, pr.run_number, pr.bs_year, pr.bs_month,
                       pri.paid_at, pr.disbursed_at, pr.approved_at, pr.status AS run_status,
                       e.employee_code, e.full_name, e.pan_no,
                       pri.gross_pay, pri.monthly_sst, pri.monthly_tds, pri.net_pay
                FROM payroll_run_items pri
                JOIN payroll_runs pr ON pr.id = pri.payroll_run_id
                JOIN hr_employees e ON e.id = pri.employee_id
                WHERE pri.tenant_id = ? AND pri.company_id = ?
                  AND pr.status IN ('APPROVED', 'DISBURSED')
                  AND (pri.monthly_tds + pri.monthly_sst) > 0
            """);
            List<Object> payrollParams = new ArrayList<>();
            payrollParams.add(tenantId);
            payrollParams.add(companyId);
            if (fiscalYearId != null) {
                payrollSql.append(" AND pr.fiscal_year_id = ?");
                payrollParams.add(fiscalYearId);
            }
            if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12) {
                payrollSql.append(" AND pr.bs_month = ?");
                payrollParams.add(nepaliMonth);
            }
            if (branchId != null) {
                payrollSql.append(" AND COALESCE(pri.branch_id, pr.branch_id) = ?");
                payrollParams.add(branchId);
            }
            payrollSql.append(" ORDER BY pr.bs_year ASC, pr.bs_month ASC, pri.id ASC");

            List<Map<String, Object>> payrollRows = jdbc.queryForList(payrollSql.toString(), payrollParams.toArray());
            if (payrollRows != null) {
                for (Map<String, Object> pr : payrollRows) {
                    LocalDate payDate = resolvePayrollPaymentDate(pr);
                    if (payDate == null) {
                        continue;
                    }
                    if (fromDate != null && payDate.isBefore(fromDate)) {
                        continue;
                    }
                    if (toDate != null && payDate.isAfter(toDate)) {
                        continue;
                    }

                    Long itemId = toLong(pr.get("id"));
                    String runNum = str(pr.get("run_number"));
                    String payDateNp = NepaliDateConverter.isConvertible(payDate)
                            ? NepaliDateConverter.format(payDate)
                            : payDate.toString();
                    String empCode = str(pr.get("employee_code"));
                    String empName = str(pr.get("full_name"));
                    String rawPan = str(pr.get("pan_no"));
                    String empPan = rawPan.isEmpty() ? "—" : rawPan;
                    String runStatus = str(pr.get("run_status"));

                    BigDecimal grossPay = dec(pr.get("gross_pay"));
                    BigDecimal sstAmt = dec(pr.get("monthly_sst"));
                    BigDecimal tdsAmt = dec(pr.get("monthly_tds"));
                    BigDecimal netPay = dec(pr.get("net_pay"));

                    if (sstAmt.signum() > 0) {
                        BigDecimal sstBase = tdsAmt.signum() > 0 ? ZERO : grossPay;
                        BigDecimal sstRowNet = tdsAmt.signum() > 0 ? ZERO : netPay;
                        String sectionCode = "SEC_87_SST";
                        String sectionName = "Sec 87 - Social Security Tax 1% (सामाजिक सुरक्षा कर १%)";
                        BigDecimal sstRate = new BigDecimal("1.00");

                        totalTaxableBase = totalTaxableBase.add(sstBase);
                        totalGross = totalGross.add(sstBase);
                        totalTds = totalTds.add(sstAmt);
                        totalNetPayable = totalNetPayable.add(sstRowNet);

                        SectionSummaryAccumulator acc = summaryMap.computeIfAbsent(
                                sectionCode + "_1",
                                k -> new SectionSummaryAccumulator(sectionCode, sectionName, sstRate)
                        );
                        acc.totalTaxableBase = acc.totalTaxableBase.add(sstBase);
                        acc.totalTdsAmount = acc.totalTdsAmount.add(sstAmt);
                        acc.count++;

                        entries.add(new TdsRegisterResponse.TdsRegisterRow(
                                itemId, runNum, payDate, payDateNp,
                                null, empCode, empName, empPan,
                                sectionName, sstRate,
                                sstBase, ZERO, sstBase, sstAmt, sstRowNet, runStatus
                        ));
                    }

                    if (tdsAmt.signum() > 0) {
                        String sectionCode = "SEC_87_SALARY";
                        String sectionName = "Sec 87 - Salary & Remuneration TDS (पारिश्रमिक आयकर कट्टी)";
                        BigDecimal effRate = grossPay.signum() > 0
                                ? tdsAmt.multiply(new BigDecimal("100")).divide(grossPay, MONEY_SCALE, RoundingMode.HALF_UP)
                                : ZERO;

                        totalTaxableBase = totalTaxableBase.add(grossPay);
                        totalGross = totalGross.add(grossPay);
                        totalTds = totalTds.add(tdsAmt);
                        totalNetPayable = totalNetPayable.add(netPay);

                        SectionSummaryAccumulator acc = summaryMap.computeIfAbsent(
                                sectionCode,
                                k -> new SectionSummaryAccumulator(sectionCode, sectionName, effRate)
                        );
                        acc.totalTaxableBase = acc.totalTaxableBase.add(grossPay);
                        acc.totalTdsAmount = acc.totalTdsAmount.add(tdsAmt);
                        acc.count++;

                        entries.add(new TdsRegisterResponse.TdsRegisterRow(
                                itemId, runNum, payDate, payDateNp,
                                null, empCode, empName, empPan,
                                sectionName, effRate,
                                grossPay, ZERO, grossPay, tdsAmt, netPay, runStatus
                        ));
                    }
                }
            }
        }

        List<TdsRegisterResponse.TdsSectionSummary> sectionSummaries = new ArrayList<>();
        for (SectionSummaryAccumulator acc : summaryMap.values()) {
            sectionSummaries.add(new TdsRegisterResponse.TdsSectionSummary(
                    acc.section,
                    acc.sectionName,
                    acc.rate,
                    acc.totalTaxableBase.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    acc.totalTdsAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                    acc.count
            ));
        }

        String monthName = (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12)
                ? NEPALI_MONTH_NAMES[nepaliMonth]
                : "All Months";

        return new TdsRegisterResponse(
                companyName,
                companyPan,
                fiscalYearCode,
                nepaliMonth,
                monthName,
                fromDate,
                toDate,
                entries,
                totalTaxableBase.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalVat.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalGross.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalTds.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalNetPayable.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                sectionSummaries,
                entries.size()
        );
    }

    private String resolveTdsSectionCode(BigDecimal rate) {
        if (rate.compareTo(new BigDecimal("10.00")) == 0) {
            return "SEC_88_RENT";
        } else if (rate.compareTo(new BigDecimal("15.00")) == 0) {
            return "SEC_88_CONSULTANCY";
        } else if (rate.compareTo(new BigDecimal("1.50")) == 0) {
            return "SEC_88_89_CONTRACT";
        } else {
            return "SEC_88_OTHER";
        }
    }

    private String resolveTdsSectionName(BigDecimal rate) {
        if (rate.compareTo(new BigDecimal("10.00")) == 0) {
            return "Sec 88 - House Rent (घर बहाल कर)";
        } else if (rate.compareTo(new BigDecimal("15.00")) == 0) {
            return "Sec 88 - Consultancy / Technical Services (परामर्श तथा सेवा)";
        } else if (rate.compareTo(new BigDecimal("1.50")) == 0) {
            return "Sec 88/89 - Contract & Supply / Services (ठेक्का तथा सेवा)";
        } else {
            return "Sec 88 - Other Withholding (अन्य कर कट्टी " + rate + "%)";
        }
    }

    private static class SectionSummaryAccumulator {
        final String section;
        final String sectionName;
        final BigDecimal rate;
        BigDecimal totalTaxableBase = ZERO;
        BigDecimal totalTdsAmount = ZERO;
        int count = 0;

        SectionSummaryAccumulator(String section, String sectionName, BigDecimal rate) {
            this.section = section;
            this.sectionName = sectionName;
            this.rate = rate;
        }
    }

    private LocalDate resolvePayrollPaymentDate(Map<String, Object> row) {
        LocalDate d = toLocalDate(row.get("paid_at"));
        if (d != null) return d;
        d = toLocalDate(row.get("disbursed_at"));
        if (d != null) return d;
        d = toLocalDate(row.get("approved_at"));
        if (d != null) return d;

        Object yObj = row.get("bs_year");
        Object mObj = row.get("bs_month");
        if (yObj instanceof Number yNum && mObj instanceof Number mNum) {
            int y = yNum.intValue();
            int m = mNum.intValue();
            try {
                int lastDay = BsCalendarData.daysInMonth(y, m);
                return NepaliDateConverter.toAd(y, m, lastDay);
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private Long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : null;
    }

    private LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof Date d) return d.toLocalDate();
        if (val instanceof Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        if (val instanceof java.util.Date ud) return new Date(ud.getTime()).toLocalDate();
        try {
            return LocalDate.parse(val.toString().trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    private BigDecimal dec(Object val) {
        if (val == null) return ZERO;
        if (val instanceof BigDecimal b) return b.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        try {
            return new BigDecimal(val.toString()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        } catch (Exception ignored) {
            return ZERO;
        }
    }
}
