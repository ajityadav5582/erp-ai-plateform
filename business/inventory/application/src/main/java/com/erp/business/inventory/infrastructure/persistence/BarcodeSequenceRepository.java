package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.BarcodeSequence;
import com.erp.business.inventory.domain.BarcodeSequenceId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BarcodeSequenceRepository extends JpaRepository<BarcodeSequence, BarcodeSequenceId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BarcodeSequence b WHERE b.tenantId = :tenantId AND b.companyId = :companyId")
    Optional<BarcodeSequence> findForUpdate(@Param("tenantId") Long tenantId,
                                            @Param("companyId") Long companyId);
}
