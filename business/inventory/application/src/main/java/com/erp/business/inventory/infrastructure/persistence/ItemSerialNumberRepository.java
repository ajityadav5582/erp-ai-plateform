package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.ItemSerialNumber;
import com.erp.business.inventory.domain.ItemSerialStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ItemSerialNumberRepository extends JpaRepository<ItemSerialNumber, Long> {

    Optional<ItemSerialNumber> findByTenantIdAndCompanyIdAndItemIdAndSerialNumber(
            Long tenantId, Long companyId, Long itemId, String serialNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM ItemSerialNumber s
            WHERE s.tenantId = :tenantId
              AND s.companyId = :companyId
              AND s.itemId = :itemId
              AND s.serialNumber = :serialNumber
            """)
    Optional<ItemSerialNumber> findBySerialForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("itemId") Long itemId,
            @Param("serialNumber") String serialNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM ItemSerialNumber s
            WHERE s.tenantId = :tenantId
              AND s.companyId = :companyId
              AND s.itemId = :itemId
              AND s.status = com.erp.business.inventory.domain.ItemSerialStatus.IN_STOCK
              AND (:branchId IS NULL OR :branchId = 0 OR s.branchId = :branchId)
            ORDER BY s.id ASC
            """)
    List<ItemSerialNumber> findAvailableForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("itemId") Long itemId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ItemSerialNumber> findByTenantIdAndCompanyIdAndSalesInvoiceIdAndStatus(
            Long tenantId, Long companyId, Long salesInvoiceId, ItemSerialStatus status);

    @Query("""
            SELECT s FROM ItemSerialNumber s
            WHERE s.tenantId = :tenantId
              AND s.companyId = :companyId
              AND (:branchId IS NULL OR s.branchId = :branchId)
              AND (:itemId IS NULL OR s.itemId = :itemId)
              AND (:status IS NULL OR s.status = :status)
              AND (:search IS NULL OR LOWER(s.serialNumber) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
            ORDER BY s.id DESC
            """)
    List<ItemSerialNumber> searchSerials(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("itemId") Long itemId,
            @Param("status") ItemSerialStatus status,
            @Param("search") String search);
}
