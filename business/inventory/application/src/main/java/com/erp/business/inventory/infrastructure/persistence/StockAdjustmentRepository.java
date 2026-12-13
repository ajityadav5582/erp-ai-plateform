package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.StockAdjustment;
import com.erp.business.inventory.domain.StockAdjustmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    Optional<StockAdjustment> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<StockAdjustment> findByTenantIdAndCompanyIdAndAdjustmentNumber(Long tenantId, Long companyId, String adjustmentNumber);

    Page<StockAdjustment> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @Query("SELECT sa FROM StockAdjustment sa WHERE sa.tenantId = :tenantId AND sa.companyId = :companyId "
         + "AND sa.warehouseId IN :warehouseIds")
    Page<StockAdjustment> findByTenantIdAndCompanyIdAndWarehouseIdIn(@Param("tenantId") Long tenantId,
                                                                     @Param("companyId") Long companyId,
                                                                     @Param("warehouseIds") Collection<Long> warehouseIds,
                                                                     Pageable pageable);

    Page<StockAdjustment> findByTenantIdAndCompanyIdAndWarehouseId(Long tenantId, Long companyId, Long warehouseId, Pageable pageable);

    Page<StockAdjustment> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, StockAdjustmentStatus status, Pageable pageable);

    @Query("SELECT sa FROM StockAdjustment sa WHERE sa.tenantId = :tenantId AND sa.companyId = :companyId "
         + "AND sa.status = :status AND sa.warehouseId IN :warehouseIds")
    Page<StockAdjustment> findByTenantIdAndCompanyIdAndStatusAndWarehouseIdIn(@Param("tenantId") Long tenantId,
                                                                              @Param("companyId") Long companyId,
                                                                              @Param("status") StockAdjustmentStatus status,
                                                                              @Param("warehouseIds") Collection<Long> warehouseIds,
                                                                              Pageable pageable);

    @Query("SELECT sa FROM StockAdjustment sa WHERE sa.tenantId = :tenantId AND sa.companyId = :companyId "
         + "AND LOWER(sa.adjustmentNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "AND sa.warehouseId IN :warehouseIds")
    Page<StockAdjustment> searchByNumberAndWarehouseIdIn(@Param("tenantId") Long tenantId,
                                                         @Param("companyId") Long companyId,
                                                         @Param("term") String term,
                                                         @Param("warehouseIds") Collection<Long> warehouseIds,
                                                         Pageable pageable);
}

