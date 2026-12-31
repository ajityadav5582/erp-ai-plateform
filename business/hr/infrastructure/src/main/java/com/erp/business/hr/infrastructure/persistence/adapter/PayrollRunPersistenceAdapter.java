package com.erp.business.hr.infrastructure.persistence.adapter;

import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemLineDto;
import com.erp.business.hr.application.port.out.PayrollRunPort;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.infrastructure.persistence.entity.HrEmployeeEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunItemEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunItemLineEntity;
import com.erp.business.hr.infrastructure.persistence.repository.HrEmployeeJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollRunItemJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollRunItemLineJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollRunJpaRepository;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class PayrollRunPersistenceAdapter implements PayrollRunPort {

    private static final ZoneId KTM_ZONE = ZoneId.of("Asia/Kathmandu");

    private final PayrollRunJpaRepository runRepo;
    private final PayrollRunItemJpaRepository itemRepo;
    private final PayrollRunItemLineJpaRepository lineRepo;
    private final HrEmployeeJpaRepository employeeRepo;

    @Override
    public List<PayrollRunDto> listRuns(
            Long tenantId,
            Long companyId,
            Long branchId,
            Integer bsYear,
            Integer bsMonth,
            PayrollRunStatus status
    ) {
        return runRepo.findScoped(tenantId, companyId, branchId, bsYear, bsMonth, status)
                .stream()
                .map(this::toRunDto)
                .toList();
    }

    @Override
    public Optional<PayrollRunDto> findRunById(Long tenantId, Long companyId, Long runId) {
        return runRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, runId).map(this::toRunDto);
    }

    @Override
    public long countRunsForPeriod(Long tenantId, Long companyId, Long branchId, int bsYear, int bsMonth) {
        return runRepo.countForPeriod(tenantId, companyId, branchId, bsYear, bsMonth);
    }

    @Override
    public PayrollRunDto createDraftRun(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            int bsYear,
            int bsMonth,
            String runNumber
    ) {
        PayrollRunEntity entity = new PayrollRunEntity();
        entity.assignScope(tenantId, companyId);
        entity.setBranchId(branchId);
        entity.setFiscalYearId(fiscalYearId);
        entity.setBsYear(bsYear);
        entity.setBsMonth(bsMonth);
        entity.setRunNumber(runNumber);
        entity.setStatus(PayrollRunStatus.DRAFT);
        return toRunDto(runRepo.save(entity));
    }

    @Override
    public List<PayrollRunItemDto> listRunItems(Long tenantId, Long companyId, Long runId) {
        List<PayrollRunItemEntity> items = itemRepo
                .findAllByTenantIdAndCompanyIdAndPayrollRunIdOrderByIdAsc(tenantId, companyId, runId);
        if (items.isEmpty()) {
            return List.of();
        }
        List<Long> itemIds = items.stream().map(PayrollRunItemEntity::getId).toList();
        Map<Long, List<PayrollRunItemLineEntity>> linesByItem = lineRepo
                .findAllByTenantIdAndCompanyIdAndPayrollRunItemIdInOrderByIdAsc(tenantId, companyId, itemIds)
                .stream()
                .collect(Collectors.groupingBy(PayrollRunItemLineEntity::getPayrollRunItemId));

        List<Long> empIds = items.stream().map(PayrollRunItemEntity::getEmployeeId).distinct().toList();
        Map<Long, HrEmployeeEntity> empMap = employeeRepo
                .findAllByTenantIdAndCompanyIdAndIdIn(tenantId, companyId, empIds)
                .stream()
                .collect(Collectors.toMap(HrEmployeeEntity::getId, Function.identity()));

        return items.stream()
                .map(i -> toItemDto(i, empMap.get(i.getEmployeeId()), linesByItem.getOrDefault(i.getId(), List.of())))
                .toList();
    }

    @Override
    public BigDecimal sumYtdTaxPaidForEmployee(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long employeeId,
            Long excludeRunId
    ) {
        if (fiscalYearId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = itemRepo.sumYtdTaxForEmployee(
                tenantId, companyId, fiscalYearId, employeeId, excludeRunId != null ? excludeRunId : -1L);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    @Override
    public PayrollRunDto saveCalculatedItems(
            Long tenantId,
            Long companyId,
            Long runId,
            List<CalculatedItemCommand> items,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalEmployerSsf,
            BigDecimal totalTds,
            BigDecimal totalNet
    ) {
        PayrollRunEntity run = runRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, runId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run", runId));

        List<PayrollRunItemEntity> existing = itemRepo
                .findAllByTenantIdAndCompanyIdAndPayrollRunIdOrderByIdAsc(tenantId, companyId, runId);
        if (!existing.isEmpty()) {
            List<Long> oldItemIds = existing.stream().map(PayrollRunItemEntity::getId).toList();
            lineRepo.deleteAllByTenantIdAndCompanyIdAndPayrollRunItemIdIn(tenantId, companyId, oldItemIds);
            lineRepo.flush();
            itemRepo.deleteAllByTenantIdAndCompanyIdAndPayrollRunId(tenantId, companyId, runId);
            itemRepo.flush();
        }

        for (CalculatedItemCommand cmd : items) {
            PayrollRunItemEntity itemEntity = new PayrollRunItemEntity();
            itemEntity.assignScope(tenantId, companyId);
            itemEntity.setBranchId(cmd.branchId());
            itemEntity.setPayrollRunId(runId);
            itemEntity.setEmployeeId(cmd.employeeId());
            itemEntity.setGrossPay(cmd.grossPay());
            itemEntity.setSsfEmployee(cmd.ssfEmployee());
            itemEntity.setSsfEmployer(cmd.ssfEmployer());
            itemEntity.setEpfEmployee(cmd.epfEmployee());
            itemEntity.setEpfEmployer(cmd.epfEmployer());
            itemEntity.setCitDeduction(cmd.citDeduction());
            itemEntity.setTaxableAnnualIncome(cmd.taxableAnnualIncome());
            itemEntity.setMonthlyTds(cmd.monthlyTds());
            itemEntity.setMonthlySst(cmd.monthlySst());
            itemEntity.setLoanDeduction(cmd.loanDeduction());
            itemEntity.setUnpaidLeaveDeduction(cmd.unpaidLeaveDeduction());
            itemEntity.setOvertimePay(cmd.overtimePay());
            itemEntity.setNetPay(cmd.netPay());
            itemEntity.setPaymentStatus(PayrollItemPaymentStatus.PENDING);

            PayrollRunItemEntity savedItem = itemRepo.save(itemEntity);
            List<PayrollRunItemLineEntity> lineEntities = cmd.lines().stream().map(l -> {
                PayrollRunItemLineEntity line = new PayrollRunItemLineEntity();
                line.assignScope(tenantId, companyId);
                line.setPayrollRunItemId(savedItem.getId());
                line.setComponentCode(l.componentCode());
                line.setComponentName(l.componentName());
                line.setComponentType(l.componentType());
                line.setAmount(l.amount());
                return line;
            }).toList();
            lineRepo.saveAll(lineEntities);
        }

        run.setTotalGross(totalGross);
        run.setTotalDeductions(totalDeductions);
        run.setTotalEmployerSsf(totalEmployerSsf);
        run.setTotalTds(totalTds);
        run.setTotalNet(totalNet);
        run.setStatus(PayrollRunStatus.CALCULATED);
        return toRunDto(runRepo.save(run));
    }

    @Override
    public PayrollRunDto markApproved(
            Long tenantId,
            Long companyId,
            Long runId,
            String accrualJvRef,
            String approvedBy,
            Instant approvedAt
    ) {
        PayrollRunEntity run = runRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, runId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run", runId));
        run.setStatus(PayrollRunStatus.APPROVED);
        run.setAccrualJvRef(accrualJvRef);
        run.setApprovedBy(approvedBy);
        run.setApprovedAt(approvedAt);
        return toRunDto(runRepo.save(run));
    }

    @Override
    public PayrollRunDto applyDisbursementBatch(
            Long tenantId,
            Long companyId,
            Long runId,
            List<Long> paidItemIds,
            List<Long> holdItemIds,
            String paymentMethod,
            Instant paidAt,
            boolean allItemsPaid,
            String disbursementJvRef,
            String disbursedBy
    ) {
        PayrollRunEntity run = runRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, runId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run", runId));

        Set<Long> paidSet = new HashSet<>(paidItemIds);
        Set<Long> holdSet = new HashSet<>(holdItemIds);
        List<PayrollRunItemEntity> items = itemRepo
                .findAllByTenantIdAndCompanyIdAndPayrollRunIdOrderByIdAsc(tenantId, companyId, runId);

        for (PayrollRunItemEntity item : items) {
            if (paidSet.contains(item.getId())) {
                item.setPaymentStatus(PayrollItemPaymentStatus.PAID);
                item.setPaymentMethod(paymentMethod);
                item.setPaidAt(paidAt);
            } else if (holdSet.contains(item.getId())) {
                item.setPaymentStatus(PayrollItemPaymentStatus.ON_HOLD);
            }
        }
        itemRepo.saveAll(items);

        run.setDisbursementJvRef(disbursementJvRef);
        if (allItemsPaid) {
            run.setStatus(PayrollRunStatus.DISBURSED);
            run.setDisbursedBy(disbursedBy);
            run.setDisbursedAt(paidAt);
        }
        return toRunDto(runRepo.save(run));
    }

    private PayrollRunDto toRunDto(PayrollRunEntity r) {
        return new PayrollRunDto(
                r.getId(),
                r.getBranchId(),
                r.getFiscalYearId(),
                r.getBsYear(),
                r.getBsMonth(),
                r.getRunNumber(),
                r.getStatus(),
                r.getTotalGross(),
                r.getTotalDeductions(),
                r.getTotalEmployerSsf(),
                r.getTotalTds(),
                r.getTotalNet(),
                r.getAccrualJvRef(),
                r.getDisbursementJvRef(),
                r.getApprovedBy(),
                r.getApprovedAt(),
                formatInstantBs(r.getApprovedAt()),
                r.getDisbursedBy(),
                r.getDisbursedAt(),
                formatInstantBs(r.getDisbursedAt())
        );
    }

    private PayrollRunItemDto toItemDto(
            PayrollRunItemEntity i,
            HrEmployeeEntity emp,
            List<PayrollRunItemLineEntity> lines
    ) {
        return new PayrollRunItemDto(
                i.getId(),
                i.getBranchId(),
                i.getPayrollRunId(),
                i.getEmployeeId(),
                emp != null ? emp.getEmployeeCode() : null,
                emp != null ? emp.getFullName() : null,
                i.getGrossPay(),
                i.getSsfEmployee(),
                i.getSsfEmployer(),
                i.getEpfEmployee(),
                i.getEpfEmployer(),
                i.getCitDeduction(),
                i.getTaxableAnnualIncome(),
                i.getMonthlyTds(),
                i.getMonthlySst(),
                i.getLoanDeduction(),
                i.getUnpaidLeaveDeduction(),
                i.getOvertimePay(),
                i.getNetPay(),
                i.getPaymentStatus(),
                i.getPaymentMethod(),
                i.getPaidAt(),
                lines.stream().map(l -> new PayrollRunItemLineDto(
                        l.getId(),
                        l.getComponentCode(),
                        l.getComponentName(),
                        l.getComponentType(),
                        l.getAmount()
                )).toList()
        );
    }

    private String formatInstantBs(Instant instant) {
        if (instant == null) {
            return null;
        }
        LocalDate adDate = instant.atZone(KTM_ZONE).toLocalDate();
        if (!NepaliDateConverter.isConvertible(adDate)) {
            return null;
        }
        return NepaliDateConverter.format(adDate);
    }
}
