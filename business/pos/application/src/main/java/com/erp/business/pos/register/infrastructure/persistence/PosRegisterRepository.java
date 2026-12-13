package com.erp.business.pos.register.infrastructure.persistence;

import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosRegisterStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link PosRegister} aggregate. Every finder is
 * tenant- and company-scoped so a query can never leak across a company boundary.
 */
public interface PosRegisterRepository extends JpaRepository<PosRegister, Long> {

    Optional<PosRegister> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<PosRegister> findByTenantIdAndCompanyIdAndRegisterCode(Long tenantId, Long companyId, String registerCode);

    Page<PosRegister> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PosRegister> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosRegister> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                          PosRegisterStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PosRegister> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosRegisterStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    List<PosRegister> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, PosRegisterStatus status);

    boolean existsByTenantIdAndCompanyIdAndRegisterCode(Long tenantId, Long companyId, String registerCode);

    @Query("SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (LOWER(r.registerCode) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(r.registerName) LIKE LOWER(CONCAT('%', :term, '%')))")
    Page<PosRegister> search(@Param("tenantId") Long tenantId,
                             @Param("companyId") Long companyId,
                             @Param("term") String term,
                             Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (LOWER(r.registerCode) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(r.registerName) LIKE LOWER(CONCAT('%', :term, '%'))) "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PosRegister> searchByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (:status IS NULL OR r.status = :status)")
    Page<PosRegister> filterRegistersNoTerm(@Param("tenantId") Long tenantId,
                                           @Param("companyId") Long companyId,
                                           @Param("status") PosRegisterStatus status,
                                           Pageable pageable);

    @Query("SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (:status IS NULL OR r.status = :status) "
            + "AND (LOWER(r.registerCode) LIKE :pattern OR LOWER(r.registerName) LIKE :pattern)")
    Page<PosRegister> filterRegistersWithPattern(@Param("tenantId") Long tenantId,
                                                @Param("companyId") Long companyId,
                                                @Param("status") PosRegisterStatus status,
                                                @Param("pattern") String pattern,
                                                Pageable pageable);

    @Query("SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.branchId = :branchId "
            + "AND (:status IS NULL OR r.status = :status)")
    Page<PosRegister> filterRegistersByBranchNoTerm(@Param("tenantId") Long tenantId,
                                                    @Param("companyId") Long companyId,
                                                    @Param("status") PosRegisterStatus status,
                                                    @Param("branchId") Long branchId,
                                                    Pageable pageable);

    @Query("SELECT r FROM PosRegister r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.branchId = :branchId "
            + "AND (:status IS NULL OR r.status = :status) "
            + "AND (LOWER(r.registerCode) LIKE :pattern OR LOWER(r.registerName) LIKE :pattern)")
    Page<PosRegister> filterRegistersByBranchWithPattern(@Param("tenantId") Long tenantId,
                                                         @Param("companyId") Long companyId,
                                                         @Param("status") PosRegisterStatus status,
                                                         @Param("pattern") String pattern,
                                                         @Param("branchId") Long branchId,
                                                         Pageable pageable);

    Page<PosRegister> findByTenantIdAndCompanyIdAndBranchId(Long tenantId, Long companyId, Long branchId, Pageable pageable);

    List<PosRegister> findByTenantIdAndCompanyIdAndBranchIdAndStatus(Long tenantId, Long companyId, Long branchId, PosRegisterStatus status);

    Optional<PosRegister> findFirstByTenantIdAndCompanyIdAndWarehouseIdAndStatus(
            Long tenantId, Long companyId, Long warehouseId, PosRegisterStatus status);

    boolean existsByTenantIdAndCompanyIdAndWarehouseId(Long tenantId, Long companyId, Long warehouseId);
}
