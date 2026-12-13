package com.erp.business.pos.transaction.infrastructure.persistence;

import com.erp.business.pos.domain.PosRecipeConsumption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PosRecipeConsumptionRepository extends JpaRepository<PosRecipeConsumption, Long> {

    List<PosRecipeConsumption> findByTenantIdAndCompanyIdAndPosTransactionId(
            Long tenantId, Long companyId, Long posTransactionId);

    @Query("""
            SELECT c FROM PosRecipeConsumption c
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND c.posTransactionId = :posTransactionId
              AND c.deductedQty > c.reversedQty
            ORDER BY c.id ASC
            """)
    List<PosRecipeConsumption> findUnreversedByTransaction(@Param("tenantId") Long tenantId,
                                                             @Param("companyId") Long companyId,
                                                             @Param("posTransactionId") Long posTransactionId);

    @Query("""
            SELECT c FROM PosRecipeConsumption c
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND c.posTransactionLineId = :posTransactionLineId
              AND c.deductedQty > c.reversedQty
            ORDER BY c.id ASC
            """)
    List<PosRecipeConsumption> findUnreversedByTransactionLine(@Param("tenantId") Long tenantId,
                                                                 @Param("companyId") Long companyId,
                                                                 @Param("posTransactionLineId") Long posTransactionLineId);

    Optional<PosRecipeConsumption> findByTenantIdAndCompanyIdAndPosTransactionLineIdAndIngredientItemId(
            Long tenantId, Long companyId, Long posTransactionLineId, Long ingredientItemId);
}
