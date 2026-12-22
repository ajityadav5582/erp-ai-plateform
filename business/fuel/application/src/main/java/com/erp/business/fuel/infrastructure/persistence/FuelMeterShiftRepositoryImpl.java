package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelShiftStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Repository
public class FuelMeterShiftRepositoryImpl implements FuelMeterShiftRepositoryCustom {

    private final EntityManager entityManager;

    public FuelMeterShiftRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<FuelMeterShift> findPostedShiftsForVarianceReport(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            LocalDate fromDate,
            LocalDate toDate,
            Long attendantId
    ) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<FuelMeterShift> cq = cb.createQuery(FuelMeterShift.class);
        Root<FuelMeterShift> s = cq.from(FuelMeterShift.class);

        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(s.get("tenantId"), tenantId));
        predicates.add(cb.equal(s.get("companyId"), companyId));
        predicates.add(cb.equal(s.get("status"), FuelShiftStatus.POSTED));

        if (branchId != null) {
            predicates.add(cb.equal(s.get("branchId"), branchId));
        }
        if (fiscalYearId != null) {
            predicates.add(cb.equal(s.get("fiscalYearId"), fiscalYearId));
        }
        if (fromDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(s.get("shiftDate"), fromDate));
        }
        if (toDate != null) {
            predicates.add(cb.lessThanOrEqualTo(s.get("shiftDate"), toDate));
        }
        if (attendantId != null) {
            predicates.add(cb.equal(s.get("cashierUserId"), attendantId));
        }

        cq.where(predicates.toArray(new Predicate[0]));
        cq.orderBy(cb.desc(s.get("shiftDate")), cb.desc(s.get("id")));

        return entityManager.createQuery(cq).getResultList();
    }
}
