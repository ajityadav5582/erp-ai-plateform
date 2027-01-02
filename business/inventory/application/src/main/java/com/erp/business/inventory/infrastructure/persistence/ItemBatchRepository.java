package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.ItemBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ItemBatchRepository extends JpaRepository<ItemBatch, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM ItemBatch b
            WHERE b.tenantId = :tenantId
              AND b.companyId = :companyId
              AND b.branchId = :branchId
              AND b.itemId = :itemId
              AND b.batchNumber = :batchNumber
            """)
    Optional<ItemBatch> findForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("itemId") Long itemId,
            @Param("batchNumber") String batchNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM ItemBatch b
            WHERE b.tenantId = :tenantId
              AND b.companyId = :companyId
              AND (b.branchId = :branchId OR (:includeZero = TRUE AND b.branchId = 0))
              AND b.itemId = :itemId
              AND b.quantityOnHand > 0
            ORDER BY b.expiryDate ASC NULLS LAST, b.id ASC
            """)
    List<ItemBatch> findFefoForUpdateByBranch(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("itemId") Long itemId,
            @Param("includeZero") boolean includeZero);

    default List<ItemBatch> findFefoForUpdateByBranch(
            Long tenantId, Long companyId, Long branchId, Long itemId) {
        return findFefoForUpdateByBranch(tenantId, companyId, branchId, itemId, false);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM ItemBatch b
            WHERE b.tenantId = :tenantId
              AND b.companyId = :companyId
              AND b.itemId = :itemId
              AND b.quantityOnHand > 0
            ORDER BY b.expiryDate ASC NULLS LAST, b.id ASC
            """)
    List<ItemBatch> findFefoForUpdateAnyBranch(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("itemId") Long itemId);

    @Query("""
            SELECT b FROM ItemBatch b
            WHERE b.tenantId = :tenantId
              AND b.companyId = :companyId
              AND (:branchId IS NULL OR b.branchId = :branchId)
              AND (:itemId IS NULL OR b.itemId = :itemId)
              AND (:includeZero = TRUE OR b.quantityOnHand > 0)
            ORDER BY b.expiryDate ASC NULLS LAST, b.id DESC
            """)
    List<ItemBatch> findBatches(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("itemId") Long itemId,
            @Param("includeZero") boolean includeZero);
}
