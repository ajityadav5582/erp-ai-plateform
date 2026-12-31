package com.erp.business.finance.application.pdc;

import com.erp.business.finance.domain.pdc.PdcCheque;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.domain.pdc.PdcStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PdcChequeRepository extends JpaRepository<PdcCheque, Long>, JpaSpecificationExecutor<PdcCheque> {

    Optional<PdcCheque> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PdcCheque p WHERE p.tenantId = :tenantId AND p.companyId = :companyId AND p.id = :id")
    Optional<PdcCheque> findByIdForUpdate(@Param("tenantId") Long tenantId,
                                          @Param("companyId") Long companyId,
                                          @Param("id") Long id);

    Optional<PdcCheque> findByTenantIdAndCompanyIdAndSourceTypeAndSourceId(
            Long tenantId,
            Long companyId,
            PdcSourceType sourceType,
            Long sourceId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PdcCheque p WHERE p.tenantId = :tenantId AND p.companyId = :companyId "
            + "AND p.sourceType = :sourceType AND p.sourceId = :sourceId")
    Optional<PdcCheque> findBySourceForUpdate(@Param("tenantId") Long tenantId,
                                              @Param("companyId") Long companyId,
                                              @Param("sourceType") PdcSourceType sourceType,
                                              @Param("sourceId") Long sourceId);

    List<PdcCheque> findByTenantIdAndCompanyIdAndStatusIn(
            Long tenantId,
            Long companyId,
            Collection<PdcStatus> statuses
    );
}
