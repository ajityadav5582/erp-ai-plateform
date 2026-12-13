package com.erp.business.pos.restaurant.infrastructure.persistence;

import com.erp.business.pos.restaurant.domain.KitchenOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KitchenOrderRepository extends JpaRepository<KitchenOrder, Long> {
    List<KitchenOrder> findByTenantIdAndCompanyIdAndTableId(Long tenantId, Long companyId, Long tableId);
    List<KitchenOrder> findByTenantIdAndCompanyId(Long tenantId, Long companyId);
    List<KitchenOrder> findByTenantIdAndCompanyIdAndTableIdAndPosTransactionIdIsNullAndStatusNot(
            Long tenantId, Long companyId, Long tableId, KitchenOrder.Status status);
    List<KitchenOrder> findByTenantIdAndCompanyIdAndSessionIdAndPosTransactionIdIsNullAndStatusNot(
            Long tenantId, Long companyId, Long sessionId, KitchenOrder.Status status);
    List<KitchenOrder> findByTenantIdAndCompanyIdAndTokenNumberAndPosTransactionIdIsNullAndStatusNot(
            Long tenantId, Long companyId, String tokenNumber, KitchenOrder.Status status);

    List<KitchenOrder> findByTenantIdAndCompanyIdAndBranchId(Long tenantId, Long companyId, Long branchId);

    @Query("SELECT k FROM KitchenOrder k WHERE k.tenantId = :tenantId AND k.companyId = :companyId "
            + "AND (k.branchId IS NULL OR k.branchId = :branchId)")
    List<KitchenOrder> findByTenantIdAndCompanyIdAndBranchOrNull(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId);

    List<KitchenOrder> findByTenantIdAndCompanyIdAndTableIdAndBranchId(Long tenantId, Long companyId, Long tableId, Long branchId);

    List<KitchenOrder> findByTenantIdAndCompanyIdAndSessionIdAndBranchIdAndPosTransactionIdIsNullAndStatusNot(
            Long tenantId, Long companyId, Long sessionId, Long branchId, KitchenOrder.Status status);

    List<KitchenOrder> findByTenantIdAndCompanyIdAndTokenNumberAndBranchIdAndPosTransactionIdIsNullAndStatusNot(
            Long tenantId, Long companyId, String tokenNumber, Long branchId, KitchenOrder.Status status);

    List<KitchenOrder> findByTenantIdAndCompanyIdAndBranchIdAndTableIdIsNullAndSessionIdIsNull(
            Long tenantId, Long companyId, Long branchId);

}
