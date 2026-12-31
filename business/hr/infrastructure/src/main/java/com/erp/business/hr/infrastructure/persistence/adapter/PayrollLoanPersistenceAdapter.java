package com.erp.business.hr.infrastructure.persistence.adapter;

import com.erp.business.hr.application.model.HrEnums.LoanInstallmentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanDto;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanInstallmentDto;
import com.erp.business.hr.application.model.PayrollLoanModels.RequestLoanCommand;
import com.erp.business.hr.application.port.out.PayrollLoanPort;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.infrastructure.persistence.entity.HrEmployeeEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollLoanEntity;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollLoanInstallmentEntity;
import com.erp.business.hr.infrastructure.persistence.repository.HrEmployeeJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollLoanInstallmentJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.PayrollLoanJpaRepository;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class PayrollLoanPersistenceAdapter implements PayrollLoanPort {

    private final PayrollLoanJpaRepository loanRepo;
    private final PayrollLoanInstallmentJpaRepository installmentRepo;
    private final HrEmployeeJpaRepository employeeRepo;

    @Override
    public List<PayrollLoanDto> listLoans(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long employeeId,
            PayrollLoanStatus status
    ) {
        List<PayrollLoanEntity> loans = loanRepo.findScoped(tenantId, companyId, branchId, employeeId, status);
        if (loans.isEmpty()) {
            return List.of();
        }
        List<Long> loanIds = loans.stream().map(PayrollLoanEntity::getId).toList();
        Map<Long, List<PayrollLoanInstallmentEntity>> instByLoan = installmentRepo
                .findAllByTenantIdAndCompanyIdAndLoanIdInOrderByInstallmentNoAsc(tenantId, companyId, loanIds)
                .stream()
                .collect(Collectors.groupingBy(PayrollLoanInstallmentEntity::getLoanId));

        List<Long> empIds = loans.stream().map(PayrollLoanEntity::getEmployeeId).distinct().toList();
        Map<Long, HrEmployeeEntity> empMap = employeeRepo
                .findAllByTenantIdAndCompanyIdAndIdIn(tenantId, companyId, empIds)
                .stream()
                .collect(Collectors.toMap(HrEmployeeEntity::getId, Function.identity()));

        return loans.stream()
                .map(l -> toDto(l, empMap.get(l.getEmployeeId()), instByLoan.getOrDefault(l.getId(), List.of())))
                .toList();
    }

    @Override
    public Optional<PayrollLoanDto> findById(Long tenantId, Long companyId, Long loanId) {
        return loanRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, loanId)
                .map(l -> {
                    HrEmployeeEntity emp = employeeRepo
                            .findByTenantIdAndCompanyIdAndId(tenantId, companyId, l.getEmployeeId())
                            .orElse(null);
                    List<PayrollLoanInstallmentEntity> installments = installmentRepo
                            .findAllByTenantIdAndCompanyIdAndLoanIdOrderByInstallmentNoAsc(tenantId, companyId, l.getId());
                    return toDto(l, emp, installments);
                });
    }

    @Override
    public Optional<PayrollLoanInstallmentDto> findNextPendingInstallmentForEmployee(
            Long tenantId,
            Long companyId,
            Long employeeId,
            int bsYear,
            int bsMonth
    ) {
        List<PayrollLoanInstallmentEntity> due = installmentRepo.findDuePendingInstallmentsForEmployee(
                tenantId, companyId, employeeId, bsYear, bsMonth);
        return due.isEmpty() ? Optional.empty() : Optional.of(toInstallmentDto(due.get(0)));
    }

    @Override
    public PayrollLoanDto createRequestedLoan(
            Long tenantId,
            Long companyId,
            Long branchId,
            RequestLoanCommand command,
            BigDecimal monthlyEmi,
            String sourceReference
    ) {
        PayrollLoanEntity entity = new PayrollLoanEntity();
        entity.assignScope(tenantId, companyId);
        entity.setBranchId(branchId);
        entity.setEmployeeId(command.employeeId());
        entity.setLoanType(command.loanType());
        entity.setPrincipalAmount(command.principalAmount().setScale(4, RoundingMode.HALF_UP));
        entity.setInterestRate(command.interestRate().setScale(2, RoundingMode.HALF_UP));
        entity.setInstallmentCount(command.installmentCount());
        entity.setMonthlyEmi(monthlyEmi.setScale(4, RoundingMode.HALF_UP));
        entity.setOutstandingBalance(command.principalAmount().setScale(4, RoundingMode.HALF_UP));
        entity.setStatus(PayrollLoanStatus.REQUESTED);
        entity.setSourceReference(sourceReference);

        PayrollLoanEntity saved = loanRepo.save(entity);
        HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getEmployeeId())
                .orElse(null);
        return toDto(saved, emp, List.of());
    }

    @Override
    public PayrollLoanDto markApproved(Long tenantId, Long companyId, Long loanId) {
        PayrollLoanEntity entity = loanRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        entity.setStatus(PayrollLoanStatus.APPROVED);
        PayrollLoanEntity saved = loanRepo.save(entity);
        HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getEmployeeId())
                .orElse(null);
        return toDto(saved, emp, List.of());
    }

    @Override
    public PayrollLoanDto markDisbursedAndCreateSchedule(
            Long tenantId,
            Long companyId,
            Long loanId,
            LocalDate disbursedDate,
            List<InstallmentDraft> schedule
    ) {
        PayrollLoanEntity entity = loanRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        entity.setStatus(PayrollLoanStatus.DISBURSED);
        entity.setDisbursedDate(disbursedDate);
        PayrollLoanEntity saved = loanRepo.save(entity);

        List<PayrollLoanInstallmentEntity> entities = schedule.stream().map(d -> {
            PayrollLoanInstallmentEntity inst = new PayrollLoanInstallmentEntity();
            inst.assignScope(tenantId, companyId);
            inst.setLoanId(saved.getId());
            inst.setInstallmentNo(d.installmentNo());
            inst.setDueBsYear(d.dueBsYear());
            inst.setDueBsMonth(d.dueBsMonth());
            inst.setPrincipalPart(d.principalPart());
            inst.setInterestPart(d.interestPart());
            inst.setTotalEmi(d.totalEmi());
            inst.setStatus(LoanInstallmentStatus.PENDING);
            return inst;
        }).toList();
        List<PayrollLoanInstallmentEntity> savedInst = installmentRepo.saveAll(entities);

        HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getEmployeeId())
                .orElse(null);
        return toDto(saved, emp, savedInst);
    }

    @Override
    public PayrollLoanDto skipInstallmentAndExtend(
            Long tenantId,
            Long companyId,
            Long loanId,
            Long installmentId,
            String reason
    ) {
        PayrollLoanEntity loan = loanRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        PayrollLoanInstallmentEntity target = installmentRepo
                .findByTenantIdAndCompanyIdAndLoanIdAndId(tenantId, companyId, loanId, installmentId)
                .orElseThrow(() -> new HrResourceNotFoundException("Loan installment", installmentId));

        target.setStatus(LoanInstallmentStatus.SKIPPED);
        target.setSkipReason(reason);
        installmentRepo.save(target);

        List<PayrollLoanInstallmentEntity> all = installmentRepo
                .findAllByTenantIdAndCompanyIdAndLoanIdOrderByInstallmentNoAsc(tenantId, companyId, loanId);
        PayrollLoanInstallmentEntity last = all.stream()
                .max(Comparator.comparingInt(PayrollLoanInstallmentEntity::getDueBsYear)
                        .thenComparingInt(PayrollLoanInstallmentEntity::getDueBsMonth)
                        .thenComparingInt(PayrollLoanInstallmentEntity::getInstallmentNo))
                .orElse(target);

        int nextMonth = last.getDueBsMonth() + 1;
        int nextYear = last.getDueBsYear();
        if (nextMonth > 12) {
            nextMonth = 1;
            nextYear++;
        }

        PayrollLoanInstallmentEntity extended = new PayrollLoanInstallmentEntity();
        extended.assignScope(tenantId, companyId);
        extended.setLoanId(loanId);
        extended.setInstallmentNo(all.stream().mapToInt(PayrollLoanInstallmentEntity::getInstallmentNo).max().orElse(0) + 1);
        extended.setDueBsYear(nextYear);
        extended.setDueBsMonth(nextMonth);
        extended.setPrincipalPart(target.getPrincipalPart());
        extended.setInterestPart(target.getInterestPart());
        extended.setTotalEmi(target.getTotalEmi());
        extended.setStatus(LoanInstallmentStatus.PENDING);
        installmentRepo.save(extended);

        List<PayrollLoanInstallmentEntity> refreshed = installmentRepo
                .findAllByTenantIdAndCompanyIdAndLoanIdOrderByInstallmentNoAsc(tenantId, companyId, loanId);
        HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, loan.getEmployeeId())
                .orElse(null);
        return toDto(loan, emp, refreshed);
    }

    @Override
    public void markInstallmentsDeducted(
            Long tenantId,
            Long companyId,
            List<InstallmentDeductionRecord> deductions
    ) {
        for (InstallmentDeductionRecord rec : deductions) {
            PayrollLoanInstallmentEntity inst = installmentRepo.findById(rec.installmentId())
                    .filter(i -> tenantId.equals(i.getTenantId()) && companyId.equals(i.getCompanyId()))
                    .orElse(null);
            if (inst == null || inst.getStatus() != LoanInstallmentStatus.PENDING) {
                continue;
            }
            inst.setStatus(LoanInstallmentStatus.DEDUCTED);
            inst.setPayrollRunItemId(rec.payrollRunItemId());
            installmentRepo.save(inst);

            loanRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, inst.getLoanId()).ifPresent(loan -> {
                BigDecimal updated = loan.getOutstandingBalance()
                        .subtract(inst.getPrincipalPart())
                        .max(BigDecimal.ZERO)
                        .setScale(4, RoundingMode.HALF_UP);
                loan.setOutstandingBalance(updated);
                if (updated.signum() == 0) {
                    loan.setStatus(PayrollLoanStatus.CLOSED);
                }
                loanRepo.save(loan);
            });
        }
    }

    private PayrollLoanDto toDto(
            PayrollLoanEntity l,
            HrEmployeeEntity emp,
            List<PayrollLoanInstallmentEntity> installments
    ) {
        String disbursedDateNp = l.getDisbursedDate() != null && NepaliDateConverter.isConvertible(l.getDisbursedDate())
                ? NepaliDateConverter.format(l.getDisbursedDate())
                : null;
        return new PayrollLoanDto(
                l.getId(),
                l.getBranchId(),
                l.getEmployeeId(),
                emp != null ? emp.getEmployeeCode() : null,
                emp != null ? emp.getFullName() : null,
                l.getLoanType(),
                l.getPrincipalAmount(),
                l.getInterestRate(),
                l.getInstallmentCount(),
                l.getMonthlyEmi(),
                l.getOutstandingBalance(),
                l.getDisbursedDate(),
                disbursedDateNp,
                l.getStatus(),
                l.getSourceReference(),
                installments.stream().map(this::toInstallmentDto).toList()
        );
    }

    private PayrollLoanInstallmentDto toInstallmentDto(PayrollLoanInstallmentEntity i) {
        return new PayrollLoanInstallmentDto(
                i.getId(),
                i.getLoanId(),
                i.getInstallmentNo(),
                i.getDueBsYear(),
                i.getDueBsMonth(),
                i.getPrincipalPart(),
                i.getInterestPart(),
                i.getTotalEmi(),
                i.getStatus(),
                i.getPayrollRunItemId(),
                i.getSkipReason()
        );
    }
}
