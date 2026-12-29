package com.erp.business.reports.tax.vat;

import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex10.VatReturnService;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class VatSummaryReportServiceImpl implements VatSummaryReportService {

    private static final int SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private static final String[] NEPALI_MONTH_NAMES = {
            "",
            "Baisakh",
            "Jestha",
            "Ashadh",
            "Shrawan",
            "Bhadra",
            "Ashwin",
            "Kartik",
            "Mangsir",
            "Poush",
            "Magh",
            "Falgun",
            "Chaitra"
    };

    private final VatReturnService vatReturnService;
    private final CompanyRepository companyRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;

    @Autowired
    public VatSummaryReportServiceImpl(
            VatReturnService vatReturnService,
            CompanyRepository companyRepository,
            CompanyFiscalYearRepository fiscalYearRepository) {
        this.vatReturnService = vatReturnService;
        this.companyRepository = companyRepository;
        this.fiscalYearRepository = fiscalYearRepository;
    }

    @Override
    public VatSummaryReportResponse getMonthlySummary(Long tenantId, Long companyId, Long fiscalYearId, Long branchId) {
        return getMonthlySummary(tenantId, companyId, fiscalYearId, branchId, LocalDate.now(NEPAL_ZONE));
    }

    VatSummaryReportResponse getMonthlySummary(
            Long tenantId, Long companyId, Long fiscalYearId, Long branchId, LocalDate todayAd) {
        if (fiscalYearId == null || fiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }

        Company company = companyRepository != null
                ? companyRepository.findById(companyId).orElse(null)
                : null;
        String companyName = company != null && company.getCompanyName() != null
                ? company.getCompanyName()
                : "Company " + companyId;
        String panNumber = company != null && company.getPanNumber() != null
                ? company.getPanNumber()
                : "";

        CompanyFiscalYear fy = fiscalYearRepository != null
                ? fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId).orElse(null)
                : null;
        String fiscalYearCode = fy != null && fy.getCode() != null
                ? fy.getCode()
                : "FY " + fiscalYearId;

        Map<Integer, VatReturnResponse> byMonth =
                vatReturnService.computeFiscalYearMonths(tenantId, companyId, fiscalYearId, branchId);

        List<BsMonthSlot> monthSlots = resolveBsMonthSlots(fy, todayAd);
        List<VatSummaryReportResponse.VatMonthlySummaryRow> rows = new ArrayList<>(monthSlots.size());

        BigDecimal totalSalesSum = ZERO;
        BigDecimal taxableSalesSum = ZERO;
        BigDecimal outputVatSum = ZERO;
        BigDecimal totalPurchasesSum = ZERO;
        BigDecimal taxablePurchasesSum = ZERO;
        BigDecimal inputVatSum = ZERO;
        BigDecimal netVatPayableSum = ZERO;

        for (BsMonthSlot slot : monthSlots) {
            VatReturnResponse r = byMonth.get(slot.month());
            BigDecimal totalSales = scale(r != null ? r.totalSales() : null);
            BigDecimal taxableSales = scale(r != null ? r.taxableSales() : null);
            BigDecimal outputVat = scale(r != null ? r.netOutputVatPayable() : null);

            BigDecimal localPurchases = scale(r != null ? r.totalLocalPurchases() : null);
            BigDecimal importTaxable = scale(r != null ? r.importPurchasesTaxable() : null);
            BigDecimal totalPurchases = localPurchases.add(importTaxable).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal taxablePurchases = scale(r != null ? r.taxableLocalPurchases() : null)
                    .add(importTaxable)
                    .setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal inputVat = scale(r != null ? r.netEligibleInputVat() : null);
            BigDecimal netVatPayable = outputVat.subtract(inputVat).setScale(SCALE, RoundingMode.HALF_UP);

            rows.add(new VatSummaryReportResponse.VatMonthlySummaryRow(
                    NEPALI_MONTH_NAMES[slot.month()] + " " + slot.year(),
                    slot.year(),
                    slot.month(),
                    slot.order(),
                    slot.startDateAd(),
                    slot.endDateAd(),
                    totalSales,
                    taxableSales,
                    outputVat,
                    totalPurchases,
                    taxablePurchases,
                    inputVat,
                    netVatPayable
            ));

            totalSalesSum = totalSalesSum.add(totalSales);
            taxableSalesSum = taxableSalesSum.add(taxableSales);
            outputVatSum = outputVatSum.add(outputVat);
            totalPurchasesSum = totalPurchasesSum.add(totalPurchases);
            taxablePurchasesSum = taxablePurchasesSum.add(taxablePurchases);
            inputVatSum = inputVatSum.add(inputVat);
            netVatPayableSum = netVatPayableSum.add(netVatPayable);
        }

        String periodRangeBs = rows.isEmpty()
                ? (fy != null && fy.getStartDateBs() != null && fy.getEndDateBs() != null
                        ? fy.getStartDateBs() + " to " + fy.getEndDateBs()
                        : "")
                : rows.get(0).monthBs() + " – " + rows.get(rows.size() - 1).monthBs();

        return new VatSummaryReportResponse(
                companyId,
                companyName,
                panNumber,
                fiscalYearId,
                fiscalYearCode,
                periodRangeBs,
                branchId,
                rows,
                new VatSummaryReportResponse.VatSummaryTotals(
                        totalSalesSum.setScale(SCALE, RoundingMode.HALF_UP),
                        taxableSalesSum.setScale(SCALE, RoundingMode.HALF_UP),
                        outputVatSum.setScale(SCALE, RoundingMode.HALF_UP),
                        totalPurchasesSum.setScale(SCALE, RoundingMode.HALF_UP),
                        taxablePurchasesSum.setScale(SCALE, RoundingMode.HALF_UP),
                        inputVatSum.setScale(SCALE, RoundingMode.HALF_UP),
                        netVatPayableSum.setScale(SCALE, RoundingMode.HALF_UP)
                )
        );
    }

    private List<BsMonthSlot> resolveBsMonthSlots(CompanyFiscalYear fy, LocalDate todayAd) {
        NepaliDate startBs = resolveStartBs(fy, todayAd);
        NepaliDate endBs = resolveEndBs(fy, startBs);

        NepaliDate effectiveEndBs = endBs;
        if (fy != null && fy.isActive() && todayAd != null) {
            try {
                NepaliDate todayBs = NepaliDateConverter.fromAd(todayAd);
                int todayYm = todayBs.year() * 100 + todayBs.month();
                int startYm = startBs.year() * 100 + startBs.month();
                int endYm = endBs.year() * 100 + endBs.month();
                if (todayYm >= startYm && todayYm < endYm) {
                    effectiveEndBs = todayBs;
                }
            } catch (Exception ignored) {
            }
        }

        List<BsMonthSlot> slots = new ArrayList<>(12);
        int year = startBs.year();
        int month = startBs.month();
        int targetYm = effectiveEndBs.year() * 100 + effectiveEndBs.month();
        int order = 1;

        while ((year * 100 + month) <= targetYm && order <= 12) {
            int maxDay = BsCalendarData.daysInMonth(year, month);
            LocalDate monthStartAd = NepaliDate.of(year, month, 1).toAdDate();
            LocalDate monthEndAd = NepaliDate.of(year, month, maxDay).toAdDate();
            slots.add(new BsMonthSlot(year, month, order++, monthStartAd, monthEndAd));

            month++;
            if (month > 12) {
                month = 1;
                year++;
            }
        }
        return slots;
    }

    private NepaliDate resolveStartBs(CompanyFiscalYear fy, LocalDate todayAd) {
        if (fy != null) {
            if (fy.getStartDateBs() != null && NepaliDate.isValid(fy.getStartDateBs())) {
                return NepaliDate.parse(fy.getStartDateBs());
            }
            if (fy.getStartDateAd() != null) {
                return NepaliDateConverter.fromAd(fy.getStartDateAd());
            }
        }
        NepaliDate ref = NepaliDateConverter.fromAd(todayAd != null ? todayAd : LocalDate.now(NEPAL_ZONE));
        int fyStartYear = ref.month() >= 4 ? ref.year() : ref.year() - 1;
        return NepaliDate.of(fyStartYear, 4, 1);
    }

    private NepaliDate resolveEndBs(CompanyFiscalYear fy, NepaliDate startBs) {
        if (fy != null) {
            if (fy.getEndDateBs() != null && NepaliDate.isValid(fy.getEndDateBs())) {
                return NepaliDate.parse(fy.getEndDateBs());
            }
            if (fy.getEndDateAd() != null) {
                return NepaliDateConverter.fromAd(fy.getEndDateAd());
            }
        }
        int endYear = startBs.month() >= 4 ? startBs.year() + 1 : startBs.year();
        int endMonth = startBs.month() == 1 ? 12 : startBs.month() - 1;
        return NepaliDate.of(endYear, endMonth, BsCalendarData.daysInMonth(endYear, endMonth));
    }

    private static BigDecimal scale(BigDecimal val) {
        return val == null ? ZERO : val.setScale(SCALE, RoundingMode.HALF_UP);
    }

    private record BsMonthSlot(int year, int month, int order, LocalDate startDateAd, LocalDate endDateAd) {}
}
