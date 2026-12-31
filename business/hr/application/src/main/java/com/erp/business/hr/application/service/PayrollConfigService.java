package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.HrEnums;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollComponentDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollConfigModels.ReplaceTaxSlabsRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SavePayrollComponentRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SaveSalaryStructureRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SaveTaxSlabRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.UpsertPayrollConfigRequest;
import com.erp.business.hr.application.port.out.PayrollConfigPort;
import com.erp.business.hr.domain.exception.HrConflictException;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.HR_CONFIG_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.HR_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class PayrollConfigService {

    private final PayrollConfigPort configPort;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;

    @Transactional(readOnly = true)
    @RequiresPermission(HR_VIEW)
    public PayrollConfigDto getConfig(Long requestedBranchId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        if (requestedBranchId != null) {
            branchScopeGuard.assertBranchAccess(tenantId, companyId, requestedBranchId);
            return resolveEffectiveConfig(tenantId, companyId, requestedBranchId);
        }
        if (branchScopeGuard.hasAllBranchAccess()) {
            return resolveEffectiveConfig(tenantId, companyId, null);
        }
        Long effectiveBranchId = branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        return resolveEffectiveConfig(tenantId, companyId, effectiveBranchId);
    }

    @Transactional(readOnly = true)
    public PayrollConfigDto resolveEffectiveConfig(Long tenantId, Long companyId, Long branchId) {
        if (branchId != null) {
            var branchConfig = configPort.findConfigForBranch(tenantId, companyId, branchId);
            if (branchConfig.isPresent()) {
                return branchConfig.get();
            }
        }
        return configPort.findCompanyDefaultConfig(tenantId, companyId)
                .orElseGet(() -> defaultConfig(branchId));
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public PayrollConfigDto upsertConfig(UpsertPayrollConfigRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = request.branchId();
        if (branchId != null) {
            branchId = branchScopeGuard.resolveWritableBranch(branchId);
        }
        UpsertPayrollConfigRequest normalized = new UpsertPayrollConfigRequest(
                branchId,
                request.payCycle(),
                request.attendanceMode(),
                request.enableSsf(),
                request.ssfEmployeeRate(),
                request.ssfEmployerRate(),
                request.autoWaiveSstForSsf(),
                request.enableEpf(),
                request.epfEmployeeRate(),
                request.epfEmployerRate(),
                request.enableCit(),
                request.standardWorkingDays(),
                request.overtimeMultiplier(),
                request.roundingMode(),
                request.salaryExpenseAccountId(),
                request.employerSsfExpenseAccountId(),
                request.salaryPayableAccountId(),
                request.ssfPayableAccountId(),
                request.tdsPayableAccountId(),
                request.epfPayableAccountId(),
                request.citPayableAccountId(),
                request.advanceReceivableAccountId(),
                request.defaultPaymentAccountId()
        );
        return configPort.saveConfig(tenantId, companyId, normalized);
    }

    @Transactional(readOnly = true)
    @RequiresPermission(HR_VIEW)
    public List<PayrollComponentDto> listComponents() {
        return configPort.listComponents(context.getTenantId(), context.getCompanyId());
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public PayrollComponentDto createComponent(SavePayrollComponentRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        String code = request.code().trim().toUpperCase();
        if (configPort.existsComponentByCode(tenantId, companyId, code)) {
            throw new HrConflictException("Payroll component code already exists: " + code);
        }
        return configPort.saveComponent(tenantId, companyId, null, request);
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public PayrollComponentDto updateComponent(Long id, SavePayrollComponentRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollComponentDto existing = configPort.findComponentById(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll component", id));
        String newCode = request.code().trim().toUpperCase();
        if (!existing.code().equalsIgnoreCase(newCode) && configPort.existsComponentByCode(tenantId, companyId, newCode)) {
            throw new HrConflictException("Payroll component code already exists: " + newCode);
        }
        return configPort.saveComponent(tenantId, companyId, id, request);
    }

    @Transactional(readOnly = true)
    @RequiresPermission(HR_VIEW)
    public List<SalaryStructureDto> listStructures() {
        return configPort.listStructures(context.getTenantId(), context.getCompanyId());
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public SalaryStructureDto createStructure(SaveSalaryStructureRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        String code = request.code().trim().toUpperCase();
        if (configPort.existsStructureByCode(tenantId, companyId, code)) {
            throw new HrConflictException("Salary structure code already exists: " + code);
        }
        validateStructureComponents(tenantId, companyId, request);
        return configPort.saveStructure(tenantId, companyId, null, request);
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public SalaryStructureDto updateStructure(Long id, SaveSalaryStructureRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        SalaryStructureDto existing = configPort.findStructureById(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Salary structure", id));
        String newCode = request.code().trim().toUpperCase();
        if (!existing.code().equalsIgnoreCase(newCode) && configPort.existsStructureByCode(tenantId, companyId, newCode)) {
            throw new HrConflictException("Salary structure code already exists: " + newCode);
        }
        validateStructureComponents(tenantId, companyId, request);
        return configPort.saveStructure(tenantId, companyId, id, request);
    }

    @Transactional(readOnly = true)
    @RequiresPermission(HR_VIEW)
    public List<PayrollTaxSlabDto> listTaxSlabs(String fiscalYearLabel, String maritalStatus) {
        String fyLabel = (fiscalYearLabel == null || fiscalYearLabel.isBlank()) ? "2083/84" : fiscalYearLabel.trim();
        String marital = (maritalStatus == null || maritalStatus.isBlank()) ? "ALL" : maritalStatus.trim().toUpperCase();
        return configPort.findTaxSlabs(context.getTenantId(), context.getCompanyId(), fyLabel, marital);
    }

    @Transactional
    @RequiresPermission(HR_CONFIG_UPDATE)
    public List<PayrollTaxSlabDto> replaceTaxSlabs(ReplaceTaxSlabsRequest request) {
        String marital = request.maritalStatus().trim().toUpperCase();
        if (!List.of("ALL", "SINGLE", "MARRIED").contains(marital)) {
            throw new HrValidationException("maritalStatus must be ALL, SINGLE, or MARRIED");
        }
        for (SaveTaxSlabRequest slab : request.slabs()) {
            if (slab.maxAmount() != null && slab.maxAmount().compareTo(slab.minAmount()) <= 0) {
                throw new HrValidationException("Tax slab maxAmount must be greater than minAmount");
            }
        }
        return configPort.replaceCompanyTaxSlabs(context.getTenantId(), context.getCompanyId(), request);
    }

    private void validateStructureComponents(Long tenantId, Long companyId, SaveSalaryStructureRequest request) {
        for (var line : request.lines()) {
            configPort.findComponentById(tenantId, companyId, line.componentId())
                    .orElseThrow(() -> new HrResourceNotFoundException("Payroll component", line.componentId()));
        }
    }

    private PayrollConfigDto defaultConfig(Long branchId) {
        return new PayrollConfigDto(
                null,
                branchId,
                HrEnums.PayCycle.MONTHLY,
                HrEnums.AttendanceMode.MANUAL_SUMMARY,
                true,
                new BigDecimal("11.00"),
                new BigDecimal("20.00"),
                true,
                false,
                new BigDecimal("10.00"),
                new BigDecimal("10.00"),
                false,
                26,
                new BigDecimal("1.50"),
                PayrollRoundingMode.NEAREST_RUPEE,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                branchId == null
        );
    }
}
