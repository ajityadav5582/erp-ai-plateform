package com.erp.business.hr.application.model;

import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PayrollExportModels {

    private PayrollExportModels() {
    }

    public record PayrollExportRow(
            PayrollRunItemDto item,
            EmployeeDto employee,
            BigDecimal basicSalary,
            BigDecimal allowancesTotal,
            BigDecimal customDeductionsTotal,
            LocalDate paymentDateAd,
            String paymentDateNp,
            String remarks
    ) {
    }

    public record PayrollExportDataset(
            String companyName,
            String companyPan,
            String companyAddress,
            String branchName,
            PayrollRunDto run,
            LocalDate periodStartAd,
            LocalDate periodEndAd,
            String periodLabelBs,
            String periodLabelAd,
            List<PayrollExportRow> rows
    ) {
    }
}
