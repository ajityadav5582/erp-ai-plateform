package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.UomConversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UomConversionRepository extends JpaRepository<UomConversion, Long> {

    Optional<UomConversion> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Query("""
            SELECT c FROM UomConversion c
            JOIN FETCH c.fromUnit
            JOIN FETCH c.toUnit
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND c.item.id = :itemId
              AND c.fromUnit.id = :fromUnitId
              AND c.toUnit.id = :toUnitId
              AND c.isActive = true
            """)
    Optional<UomConversion> findActiveItemConversion(@Param("tenantId") Long tenantId,
                                                     @Param("companyId") Long companyId,
                                                     @Param("itemId") Long itemId,
                                                     @Param("fromUnitId") Long fromUnitId,
                                                     @Param("toUnitId") Long toUnitId);

    @Query("""
            SELECT c FROM UomConversion c
            JOIN FETCH c.fromUnit
            JOIN FETCH c.toUnit
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND c.item IS NULL
              AND c.fromUnit.id = :fromUnitId
              AND c.toUnit.id = :toUnitId
              AND c.isActive = true
            """)
    Optional<UomConversion> findActiveCompanyConversion(@Param("tenantId") Long tenantId,
                                                        @Param("companyId") Long companyId,
                                                        @Param("fromUnitId") Long fromUnitId,
                                                        @Param("toUnitId") Long toUnitId);

    @Query("""
            SELECT c FROM UomConversion c
            JOIN FETCH c.fromUnit
            JOIN FETCH c.toUnit
            LEFT JOIN FETCH c.item
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND (:itemId IS NULL AND c.item IS NULL OR c.item.id = :itemId)
              AND c.fromUnit.id = :fromUnitId
              AND c.toUnit.id = :toUnitId
            """)
    Optional<UomConversion> findExistingRule(@Param("tenantId") Long tenantId,
                                             @Param("companyId") Long companyId,
                                             @Param("itemId") Long itemId,
                                             @Param("fromUnitId") Long fromUnitId,
                                             @Param("toUnitId") Long toUnitId);

    @Query("""
            SELECT c FROM UomConversion c
            JOIN FETCH c.fromUnit
            JOIN FETCH c.toUnit
            LEFT JOIN FETCH c.item
            WHERE c.tenantId = :tenantId
              AND c.companyId = :companyId
              AND c.isActive = true
            ORDER BY c.id ASC
            """)
    List<UomConversion> findAllActiveByCompany(@Param("tenantId") Long tenantId,
                                               @Param("companyId") Long companyId);
}
