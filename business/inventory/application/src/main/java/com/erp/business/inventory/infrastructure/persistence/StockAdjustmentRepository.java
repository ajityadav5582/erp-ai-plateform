package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.StockAdjustment;
import com.erp.business.inventory.domain.StockAdjustmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    Optional<StockAdjustment> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<StockAdjustment> findByTenantIdAndCompanyIdAndAdjustmentNumber(Long tenantId, Long companyId, String adjustmentNumber);

    Page<StockAdjustment> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    Page<StockAdjustment> findByTenantIdAndCompanyIdAndWarehouseId(Long tenantId, Long companyId, Long warehouseId, Pageable pageable);

    Page<StockAdjustment> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, StockAdjustmentStatus status, Pageable pageable);

    @Query("SELECT sa FROM StockAdjustment sa WHERE sa.tenantId = :tenantId AND sa.companyId = :companyId "
         + "AND LOWER(sa.adjustmentNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<StockAdjustment> searchByNumber(@Param("tenantId") Long tenantId,
                                         @Param("companyId") Long companyId,
                                         @Param("term") String term,
                                         Pageable pageable);
}

