package com.erp.business.hr.infrastructure.persistence.adapter;

import com.erp.business.hr.application.model.PayrollConfigModels.PayrollComponentDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollConfigModels.ReplaceTaxSlabsRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureLineDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SavePayrollComponentRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SaveSalaryStructureRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.UpsertPayrollConfigRequest;
import com.erp.business.hr.application.port.out.PayrollConfigPort;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollComponentEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollConfigEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollTaxSlabEntity;
import com.erp.business.hr.infrastructure.persistence.entity.SalaryStructureEntity;
import com.erp.business.hr.infrastructure.persistence.entity.SalaryStructureLineEntity;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollComponentJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollConfigJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollTaxSlabJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.SalaryStructureJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.SalaryStructureLineJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class PayrollConfigPersistenceAdapter implements PayrollConfigPort {

    private final PayrollConfigJpaRepository configRepo;
    private final PayrollComponentJpaRepository componentRepo;
    private final SalaryStructureJpaRepository structureRepo;
    private final SalaryStructureLineJpaRepository structureLineRepo;
    private final PayrollTaxSlabJpaRepository taxSlabRepo;

    @Override
    public Optional<PayrollConfigDto> findConfigForBranch(Long tenantId, Long companyId, Long branchId) {
        return configRepo.findByTenantIdAndCompanyIdAndBranchId(tenantId, companyId, branchId)
                .map(this::toConfigDto);
    }

    @Override
    public Optional<PayrollConfigDto> findCompanyDefaultConfig(Long tenantId, Long companyId) {
        return configRepo.findByTenantIdAndCompanyIdAndBranchIdIsNull(tenantId, companyId)
                .map(this::toConfigDto);
    }

    @Override
    public PayrollConfigDto saveConfig(Long tenantId, Long companyId, UpsertPayrollConfigRequest req) {
        PayrollConfigEntity entity = req.branchId() != null
                ? configRepo.findByTenantIdAndCompanyIdAndBranchId(tenantId, companyId, req.branchId())
                        .orElseGet(PayrollConfigEntity::new)
                : configRepo.findByTenantIdAndCompanyIdAndBranchIdIsNull(tenantId, companyId)
                        .orElseGet(PayrollConfigEntity::new);

        entity.assignScope(tenantId, companyId);
        entity.setBranchId(req.branchId());
        entity.setPayCycle(req.payCycle());
        entity.setAttendanceMode(req.attendanceMode());
        entity.setEnableSsf(req.enableSsf());
        entity.setSsfEmployeeRate(req.ssfEmployeeRate());
        entity.setSsfEmployerRate(req.ssfEmployerRate());
        entity.setAutoWaiveSstForSsf(req.autoWaiveSstForSsf());
        entity.setEnableEpf(req.enableEpf());
        entity.setEpfEmployeeRate(req.epfEmployeeRate());
        entity.setEpfEmployerRate(req.epfEmployerRate());
        entity.setEnableCit(req.enableCit());
        entity.setStandardWorkingDays(req.standardWorkingDays());
        entity.setOvertimeMultiplier(req.overtimeMultiplier());
        entity.setRoundingMode(req.roundingMode());
        entity.setSalaryExpenseAccountId(req.salaryExpenseAccountId());
        entity.setEmployerSsfExpenseAccountId(req.employerSsfExpenseAccountId());
        entity.setSalaryPayableAccountId(req.salaryPayableAccountId());
        entity.setSsfPayableAccountId(req.ssfPayableAccountId());
        entity.setTdsPayableAccountId(req.tdsPayableAccountId());
        entity.setEpfPayableAccountId(req.epfPayableAccountId());
        entity.setCitPayableAccountId(req.citPayableAccountId());
        entity.setAdvanceReceivableAccountId(req.advanceReceivableAccountId());
        entity.setDefaultPaymentAccountId(req.defaultPaymentAccountId());

        return toConfigDto(configRepo.save(entity));
    }

    @Override
    public List<PayrollComponentDto> listComponents(Long tenantId, Long companyId) {
        return componentRepo.findAllByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)
                .stream()
                .map(this::toComponentDto)
                .toList();
    }

    @Override
    public Optional<PayrollComponentDto> findComponentById(Long tenantId, Long companyId, Long componentId) {
        return componentRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, componentId)
                .map(this::toComponentDto);
    }

    @Override
    public boolean existsComponentByCode(Long tenantId, Long companyId, String code) {
        return componentRepo.existsByTenantIdAndCompanyIdAndCodeIgnoreCase(tenantId, companyId, code);
    }

    @Override
    public PayrollComponentDto saveComponent(
            Long tenantId,
            Long companyId,
            Long existingId,
            SavePayrollComponentRequest req
    ) {
        PayrollComponentEntity entity = existingId != null
                ? componentRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, existingId)
                        .orElseThrow(() -> new HrResourceNotFoundException("Payroll component", existingId))
                : new PayrollComponentEntity();
        entity.assignScope(tenantId, companyId);
        entity.setCode(req.code().trim().toUpperCase());
        entity.setName(req.name().trim());
        entity.setComponentType(req.componentType());
        entity.setCalculationType(req.calculationType());
        entity.setDefaultValue(req.defaultValue());
        entity.setTaxable(req.taxable());
        entity.setSsfBase(req.ssfBase());
        entity.setShowOnPayslip(req.showOnPayslip());
        entity.setGlAccountId(req.glAccountId());
        if (req.active() != null) {
            entity.setActive(req.active());
        } else if (existingId == null) {
            entity.setActive(true);
        }
        return toComponentDto(componentRepo.save(entity));
    }

    @Override
    public List<SalaryStructureDto> listStructures(Long tenantId, Long companyId) {
        Map<Long, PayrollComponentEntity> componentMap = componentRepo
                .findAllByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)
                .stream()
                .collect(Collectors.toMap(PayrollComponentEntity::getId, Function.identity()));

        return structureRepo.findAllByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)
                .stream()
                .map(s -> toStructureDto(tenantId, companyId, s, componentMap))
                .toList();
    }

    @Override
    public Optional<SalaryStructureDto> findStructureById(Long tenantId, Long companyId, Long structureId) {
        return structureRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, structureId)
                .map(s -> {
                    Map<Long, PayrollComponentEntity> componentMap = componentRepo
                            .findAllByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)
                            .stream()
                            .collect(Collectors.toMap(PayrollComponentEntity::getId, Function.identity()));
                    return toStructureDto(tenantId, companyId, s, componentMap);
                });
    }

    @Override
    public boolean existsStructureByCode(Long tenantId, Long companyId, String code) {
        return structureRepo.existsByTenantIdAndCompanyIdAndCodeIgnoreCase(tenantId, companyId, code);
    }

    @Override
    public SalaryStructureDto saveStructure(
            Long tenantId,
            Long companyId,
            Long existingId,
            SaveSalaryStructureRequest req
    ) {
        SalaryStructureEntity entity = existingId != null
                ? structureRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, existingId)
                        .orElseThrow(() -> new HrResourceNotFoundException("Salary structure", existingId))
                : new SalaryStructureEntity();
        entity.assignScope(tenantId, companyId);
        entity.setCode(req.code().trim().toUpperCase());
        entity.setName(req.name().trim());
        entity.setDescription(req.description() != null ? req.description().trim() : null);
        if (req.active() != null) {
            entity.setActive(req.active());
        } else if (existingId == null) {
            entity.setActive(true);
        }
        SalaryStructureEntity saved = structureRepo.save(entity);

        if (existingId != null) {
            structureLineRepo.deleteAllByTenantIdAndCompanyIdAndSalaryStructureId(tenantId, companyId, saved.getId());
            structureLineRepo.flush();
        }

        List<SalaryStructureLineEntity> lines = req.lines().stream().map(lineReq -> {
            SalaryStructureLineEntity line = new SalaryStructureLineEntity();
            line.assignScope(tenantId, companyId);
            line.setSalaryStructureId(saved.getId());
            line.setComponentId(lineReq.componentId());
            line.setOverrideCalculationType(lineReq.overrideCalculationType());
            line.setOverrideValue(lineReq.overrideValue());
            line.setSortOrder(lineReq.sortOrder());
            return line;
        }).toList();
        structureLineRepo.saveAll(lines);

        Map<Long, PayrollComponentEntity> componentMap = componentRepo
                .findAllByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)
                .stream()
                .collect(Collectors.toMap(PayrollComponentEntity::getId, Function.identity()));
        return toStructureDto(tenantId, companyId, saved, componentMap);
    }

    @Override
    public List<PayrollTaxSlabDto> findTaxSlabs(
            Long tenantId,
            Long companyId,
            String fiscalYearLabel,
            String maritalStatus
    ) {
        List<PayrollTaxSlabEntity> rows = taxSlabRepo
                .findAllByTenantIdAndCompanyIdAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
                        tenantId, companyId, fiscalYearLabel, maritalStatus);
        if (rows.isEmpty() && !"ALL".equalsIgnoreCase(maritalStatus)) {
            rows = taxSlabRepo.findAllByTenantIdAndCompanyIdAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
                    tenantId, companyId, fiscalYearLabel, "ALL");
        }
        if (rows.isEmpty()) {
            rows = taxSlabRepo.findAllByTenantIdIsNullAndCompanyIdIsNullAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
                    fiscalYearLabel, maritalStatus);
        }
        if (rows.isEmpty() && !"ALL".equalsIgnoreCase(maritalStatus)) {
            rows = taxSlabRepo.findAllByTenantIdIsNullAndCompanyIdIsNullAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
                    fiscalYearLabel, "ALL");
        }
        return rows.stream().map(this::toTaxSlabDto).toList();
    }

    @Override
    public List<PayrollTaxSlabDto> replaceCompanyTaxSlabs(Long tenantId, Long companyId, ReplaceTaxSlabsRequest req) {
        String fyLabel = req.fiscalYearLabel().trim();
        String marital = req.maritalStatus().trim().toUpperCase();
        taxSlabRepo.deleteAllByTenantIdAndCompanyIdAndFiscalYearLabelAndMaritalStatus(
                tenantId, companyId, fyLabel, marital);
        taxSlabRepo.flush();

        List<PayrollTaxSlabEntity> entities = req.slabs().stream().map(s -> {
            PayrollTaxSlabEntity e = new PayrollTaxSlabEntity();
            e.setTenantId(tenantId);
            e.setCompanyId(companyId);
            e.setFiscalYearId(req.fiscalYearId());
            e.setFiscalYearLabel(fyLabel);
            e.setMaritalStatus(marital);
            e.setMinAmount(s.minAmount());
            e.setMaxAmount(s.maxAmount());
            e.setTaxRate(s.taxRate());
            e.setSstBand(s.sstBand());
            e.setSortOrder(s.sortOrder());
            return e;
        }).toList();

        return taxSlabRepo.saveAll(entities).stream().map(this::toTaxSlabDto).toList();
    }

    private PayrollConfigDto toConfigDto(PayrollConfigEntity e) {
        return new PayrollConfigDto(
                e.getId(),
                e.getBranchId(),
                e.getPayCycle(),
                e.getAttendanceMode(),
                e.isEnableSsf(),
                e.getSsfEmployeeRate(),
                e.getSsfEmployerRate(),
                e.isAutoWaiveSstForSsf(),
                e.isEnableEpf(),
                e.getEpfEmployeeRate(),
                e.getEpfEmployerRate(),
                e.isEnableCit(),
                e.getStandardWorkingDays(),
                e.getOvertimeMultiplier(),
                e.getRoundingMode(),
                e.getSalaryExpenseAccountId(),
                e.getEmployerSsfExpenseAccountId(),
                e.getSalaryPayableAccountId(),
                e.getSsfPayableAccountId(),
                e.getTdsPayableAccountId(),
                e.getEpfPayableAccountId(),
                e.getCitPayableAccountId(),
                e.getAdvanceReceivableAccountId(),
                e.getDefaultPaymentAccountId(),
                e.getBranchId() == null
        );
    }

    private PayrollComponentDto toComponentDto(PayrollComponentEntity e) {
        return new PayrollComponentDto(
                e.getId(),
                e.getCode(),
                e.getName(),
                e.getComponentType(),
                e.getCalculationType(),
                e.getDefaultValue(),
                e.isTaxable(),
                e.isSsfBase(),
                e.isShowOnPayslip(),
                e.getGlAccountId(),
                e.isActive()
        );
    }

    private SalaryStructureDto toStructureDto(
            Long tenantId,
            Long companyId,
            SalaryStructureEntity s,
            Map<Long, PayrollComponentEntity> componentMap
    ) {
        List<SalaryStructureLineDto> lines = structureLineRepo
                .findAllByTenantIdAndCompanyIdAndSalaryStructureIdOrderBySortOrderAsc(tenantId, companyId, s.getId())
                .stream()
                .map(line -> {
                    PayrollComponentEntity comp = componentMap.get(line.getComponentId());
                    BigDecimal val = line.getOverrideValue() != null
                            ? line.getOverrideValue()
                            : (comp != null ? comp.getDefaultValue() : BigDecimal.ZERO);
                    var calcType = line.getOverrideCalculationType() != null
                            ? line.getOverrideCalculationType()
                            : (comp != null ? comp.getCalculationType() : null);
                    return new SalaryStructureLineDto(
                            line.getId(),
                            line.getComponentId(),
                            comp != null ? comp.getCode() : "COMP-" + line.getComponentId(),
                            comp != null ? comp.getName() : "Component " + line.getComponentId(),
                            comp != null ? comp.getComponentType() : null,
                            calcType,
                            val,
                            comp != null && comp.isTaxable(),
                            comp != null && comp.isSsfBase(),
                            line.getSortOrder()
                    );
                })
                .toList();
        return new SalaryStructureDto(s.getId(), s.getCode(), s.getName(), s.getDescription(), s.isActive(), lines);
    }

    private PayrollTaxSlabDto toTaxSlabDto(PayrollTaxSlabEntity e) {
        return new PayrollTaxSlabDto(
                e.getId(),
                e.getTenantId() == null && e.getCompanyId() == null,
                e.getFiscalYearLabel(),
                e.getMaritalStatus(),
                e.getMinAmount(),
                e.getMaxAmount(),
                e.getTaxRate(),
                e.isSstBand(),
                e.getSortOrder()
        );
    }
}
