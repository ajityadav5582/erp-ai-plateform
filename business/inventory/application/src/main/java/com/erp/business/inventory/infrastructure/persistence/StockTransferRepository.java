package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.StockTransfer;
import com.erp.business.inventory.domain.StockTransferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface StockTransferRepository extends JpaRepository<StockTransfer, Long> {

    Optional<StockTransfer> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<StockTransfer> findByTenantIdAndCompanyIdAndTransferNumber(Long tenantId, Long companyId, String transferNumber);

    Page<StockTransfer> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    Page<StockTransfer> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, StockTransferStatus status, Pageable pageable);

    @Query("SELECT t FROM StockTransfer t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:sourceWarehouseId IS NULL OR t.sourceWarehouseId = :sourceWarehouseId) "
            + "AND (:destinationWarehouseId IS NULL OR t.destinationWarehouseId = :destinationWarehouseId) "
            + "AND (:status IS NULL OR t.status = :status)")
    Page<StockTransfer> findWithFiltersNoTerm(@Param("tenantId") Long tenantId,
                                              @Param("companyId") Long companyId,
                                              @Param("sourceWarehouseId") Long sourceWarehouseId,
                                              @Param("destinationWarehouseId") Long destinationWarehouseId,
                                              @Param("status") StockTransferStatus status,
                                              Pageable pageable);

    @Query("SELECT t FROM StockTransfer t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:sourceWarehouseId IS NULL OR t.sourceWarehouseId = :sourceWarehouseId) "
            + "AND (:destinationWarehouseId IS NULL OR t.destinationWarehouseId = :destinationWarehouseId) "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND LOWER(t.transferNumber) LIKE :pattern")
    Page<StockTransfer> findWithFiltersWithPattern(@Param("tenantId") Long tenantId,
                                                   @Param("companyId") Long companyId,
                                                   @Param("sourceWarehouseId") Long sourceWarehouseId,
                                                   @Param("destinationWarehouseId") Long destinationWarehouseId,
                                                   @Param("status") StockTransferStatus status,
                                                   @Param("pattern") String pattern,
                                                   Pageable pageable);

    @Query("SELECT t FROM StockTransfer t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:sourceWarehouseId IS NULL OR t.sourceWarehouseId = :sourceWarehouseId) "
            + "AND (:destinationWarehouseId IS NULL OR t.destinationWarehouseId = :destinationWarehouseId) "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (t.sourceWarehouseId IN :warehouseIds OR t.destinationWarehouseId IN :warehouseIds)")
    Page<StockTransfer> findWithFiltersNoTermAndWarehouseIdIn(@Param("tenantId") Long tenantId,
                                                                @Param("companyId") Long companyId,
                                                                @Param("sourceWarehouseId") Long sourceWarehouseId,
                                                                @Param("destinationWarehouseId") Long destinationWarehouseId,
                                                                @Param("status") StockTransferStatus status,
                                                                @Param("warehouseIds") Collection<Long> warehouseIds,
                                                                Pageable pageable);

    @Query("SELECT t FROM StockTransfer t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:sourceWarehouseId IS NULL OR t.sourceWarehouseId = :sourceWarehouseId) "
            + "AND (:destinationWarehouseId IS NULL OR t.destinationWarehouseId = :destinationWarehouseId) "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND LOWER(t.transferNumber) LIKE :pattern "
            + "AND (t.sourceWarehouseId IN :warehouseIds OR t.destinationWarehouseId IN :warehouseIds)")
    Page<StockTransfer> findWithFiltersWithPatternAndWarehouseIdIn(@Param("tenantId") Long tenantId,
                                                                     @Param("companyId") Long companyId,
                                                                     @Param("sourceWarehouseId") Long sourceWarehouseId,
                                                                     @Param("destinationWarehouseId") Long destinationWarehouseId,
                                                                     @Param("status") StockTransferStatus status,
                                                                     @Param("pattern") String pattern,
                                                                     @Param("warehouseIds") Collection<Long> warehouseIds,
                                                                     Pageable pageable);
}

