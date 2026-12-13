package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.Recipe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    Optional<Recipe> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<Recipe> findByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(
            Long tenantId, Long companyId, Long finishedItemId);

    @Query("""
            SELECT DISTINCT r FROM Recipe r
            JOIN FETCH r.finishedItem
            JOIN FETCH r.yieldUom
            LEFT JOIN FETCH r.lines l
            LEFT JOIN FETCH l.ingredientItem
            LEFT JOIN FETCH l.uom
            WHERE r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND r.finishedItem.id = :finishedItemId
              AND r.isActive = true
            """)
    Optional<Recipe> findActiveWithLinesByFinishedItemId(@Param("tenantId") Long tenantId,
                                                         @Param("companyId") Long companyId,
                                                         @Param("finishedItemId") Long finishedItemId);

    @Query("""
            SELECT COALESCE(MAX(r.versionNo), 0)
            FROM Recipe r
            WHERE r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND r.finishedItem.id = :finishedItemId
            """)
    Integer findMaxVersionNoByFinishedItemId(@Param("tenantId") Long tenantId,
                                             @Param("companyId") Long companyId,
                                             @Param("finishedItemId") Long finishedItemId);

    @Query("""
            SELECT DISTINCT r FROM Recipe r
            JOIN FETCH r.finishedItem
            JOIN FETCH r.yieldUom
            WHERE r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND r.isActive = true
            ORDER BY r.name ASC
            """)
    List<Recipe> findAllActiveByCompany(@Param("tenantId") Long tenantId,
                                        @Param("companyId") Long companyId);

    boolean existsByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(
            Long tenantId, Long companyId, Long finishedItemId);
}
