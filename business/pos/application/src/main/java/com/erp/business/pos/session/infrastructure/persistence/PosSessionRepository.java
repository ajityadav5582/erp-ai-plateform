package com.erp.business.pos.session.infrastructure.persistence;

import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link PosSession} aggregate. Every finder is
 * tenant- and company-scoped so a query can never leak across a company boundary.
 */
public interface PosSessionRepository extends JpaRepository<PosSession, Long> {

    Optional<PosSession> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<PosSession> findByTenantIdAndCompanyIdAndSessionNumber(Long tenantId, Long companyId, String sessionNumber);

    boolean existsByTenantIdAndCompanyIdAndSessionNumber(Long tenantId, Long companyId, String sessionNumber);

    Page<PosSession> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosSession> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                         PosSessionStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND s.status = :status AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosSessionStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosSession> findByTenantIdAndCompanyIdAndRegisterId(Long tenantId, Long companyId,
                                                             Long registerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND s.registerId = :registerId AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> findByTenantIdAndCompanyIdAndRegisterIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Optional<PosSession> findByTenantIdAndCompanyIdAndRegisterIdAndStatus(Long tenantId, Long companyId,
                                                                          Long registerId, PosSessionStatus status);

    List<PosSession> findByTenantIdAndCompanyIdAndRegisterIdInAndStatus(Long tenantId, Long companyId,
                                                                        Collection<Long> registerIds, PosSessionStatus status);

    List<PosSession> findByTenantIdAndCompanyIdAndCashierIdAndStatus(Long tenantId, Long companyId,
                                                                     String cashierId, PosSessionStatus status);

    @Query("SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND LOWER(s.sessionNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<PosSession> search(@Param("tenantId") Long tenantId,
                            @Param("companyId") Long companyId,
                            @Param("term") String term,
                            Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND LOWER(s.sessionNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> searchByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND (:registerId IS NULL OR s.registerId = :registerId)")
    Page<PosSession> filterSessionsNoTerm(@Param("tenantId") Long tenantId,
                                         @Param("companyId") Long companyId,
                                         @Param("status") PosSessionStatus status,
                                         @Param("registerId") Long registerId,
                                         Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND (:registerId IS NULL OR s.registerId = :registerId) "
            + "AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> filterSessionsNoTermAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosSessionStatus status,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND (:registerId IS NULL OR s.registerId = :registerId) "
            + "AND (LOWER(s.sessionNumber) LIKE :pattern "
            + "     OR LOWER(s.cashierName) LIKE :pattern "
            + "     OR LOWER(s.registerName) LIKE :pattern)")
    Page<PosSession> filterSessionsWithPattern(@Param("tenantId") Long tenantId,
                                               @Param("companyId") Long companyId,
                                               @Param("status") PosSessionStatus status,
                                               @Param("registerId") Long registerId,
                                               @Param("pattern") String pattern,
                                               Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT s FROM PosSession s WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND (:registerId IS NULL OR s.registerId = :registerId) "
            + "AND (LOWER(s.sessionNumber) LIKE :pattern "
            + "     OR LOWER(s.cashierName) LIKE :pattern "
            + "     OR LOWER(s.registerName) LIKE :pattern) "
            + "AND (s.registerId IN (SELECT r.id FROM PosRegister r WHERE r.tenantId = :tenantId "
            + "AND r.companyId = :companyId AND (r.branchId IS NULL OR r.branchId = :branchId)))")
    org.springframework.data.domain.Page<PosSession> filterSessionsWithPatternAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosSessionStatus status,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("pattern") String pattern,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT COUNT(s) > 0 FROM PosSession s JOIN PosRegister r ON s.registerId = r.id "
            + "WHERE s.tenantId = :tenantId AND s.companyId = :companyId "
            + "AND r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.warehouseId = :warehouseId AND s.status = com.erp.business.pos.domain.PosSessionStatus.OPEN")
    boolean existsOpenSessionForWarehouse(@Param("tenantId") Long tenantId,
                                          @Param("companyId") Long companyId,
                                          @Param("warehouseId") Long warehouseId);
}
