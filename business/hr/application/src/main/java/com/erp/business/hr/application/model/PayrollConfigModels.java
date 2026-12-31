package com.erp.business.hr.application.model;

import com.erp.business.hr.domain.payroll.CalculationType;
import com.erp.business.hr.domain.payroll.ComponentType;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class PayrollConfigModels {

    private PayrollConfigModels() {
    }

    public record PayrollConfigDto(
            Long id,
            Long branchId,
            HrEnums.PayCycle payCycle,
            HrEnums.AttendanceMode attendanceMode,
            boolean enableSsf,
            BigDecimal ssfEmployeeRate,
            BigDecimal ssfEmployerRate,
            boolean autoWaiveSstForSsf,
            boolean enableEpf,
            BigDecimal epfEmployeeRate,
            BigDecimal epfEmployerRate,
            boolean enableCit,
            int standardWorkingDays,
            BigDecimal overtimeMultiplier,
            PayrollRoundingMode roundingMode,
            Long salaryExpenseAccountId,
            Long employerSsfExpenseAccountId,
            Long salaryPayableAccountId,
            Long ssfPayableAccountId,
            Long tdsPayableAccountId,
            Long epfPayableAccountId,
            Long citPayableAccountId,
            Long advanceReceivableAccountId,
            Long defaultPaymentAccountId,
            boolean companyDefault
    ) {
    }

    public record UpsertPayrollConfigRequest(
            Long branchId,
            @NotNull HrEnums.PayCycle payCycle,
            @NotNull HrEnums.AttendanceMode attendanceMode,
            boolean enableSsf,
            @NotNull @DecimalMin("0") BigDecimal ssfEmployeeRate,
            @NotNull @DecimalMin("0") BigDecimal ssfEmployerRate,
            boolean autoWaiveSstForSsf,
            boolean enableEpf,
            @NotNull @DecimalMin("0") BigDecimal epfEmployeeRate,
            @NotNull @DecimalMin("0") BigDecimal epfEmployerRate,
            boolean enableCit,
            @Min(1) int standardWorkingDays,
            @NotNull @DecimalMin("0.1") BigDecimal overtimeMultiplier,
            @NotNull PayrollRoundingMode roundingMode,
            Long salaryExpenseAccountId,
            Long employerSsfExpenseAccountId,
            Long salaryPayableAccountId,
            Long ssfPayableAccountId,
            Long tdsPayableAccountId,
            Long epfPayableAccountId,
            Long citPayableAccountId,
            Long advanceReceivableAccountId,
            Long defaultPaymentAccountId
    ) {
    }

    public record PayrollComponentDto(
            Long id,
            String code,
            String name,
            ComponentType componentType,
            CalculationType calculationType,
            BigDecimal defaultValue,
            boolean taxable,
            boolean ssfBase,
            boolean showOnPayslip,
            Long glAccountId,
            boolean active
    ) {
    }

    public record SavePayrollComponentRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotNull ComponentType componentType,
            @NotNull CalculationType calculationType,
            @NotNull @DecimalMin("0") BigDecimal defaultValue,
            boolean taxable,
            boolean ssfBase,
            boolean showOnPayslip,
            Long glAccountId,
            Boolean active
    ) {
    }

    public record SalaryStructureLineDto(
            Long id,
            Long componentId,
            String componentCode,
            String componentName,
            ComponentType componentType,
            CalculationType calculationType,
            BigDecimal value,
            boolean taxable,
            boolean ssfBase,
            int sortOrder
    ) {
    }

    public record SalaryStructureDto(
            Long id,
            String code,
            String name,
            String description,
            boolean active,
            List<SalaryStructureLineDto> lines
    ) {
    }

    public record SaveSalaryStructureLineRequest(
            @NotNull Long componentId,
            CalculationType overrideCalculationType,
            BigDecimal overrideValue,
            int sortOrder
    ) {
    }

    public record SaveSalaryStructureRequest(
            @NotBlank String code,
            @NotBlank String name,
            String description,
            Boolean active,
            @NotNull @Valid List<SaveSalaryStructureLineRequest> lines
    ) {
    }

    public record PayrollTaxSlabDto(
            Long id,
            boolean systemDefault,
            String fiscalYearLabel,
            String maritalStatus,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            BigDecimal taxRate,
            boolean sstBand,
            int sortOrder
    ) {
    }

    public record SaveTaxSlabRequest(
            @NotNull @DecimalMin("0") BigDecimal minAmount,
            BigDecimal maxAmount,
            @NotNull @DecimalMin("0") BigDecimal taxRate,
            boolean sstBand,
            int sortOrder
    ) {
    }

    public record ReplaceTaxSlabsRequest(
            @NotBlank String fiscalYearLabel,
            @NotBlank String maritalStatus,
            Long fiscalYearId,
            @NotEmpty @Valid List<SaveTaxSlabRequest> slabs
    ) {
    }
}
