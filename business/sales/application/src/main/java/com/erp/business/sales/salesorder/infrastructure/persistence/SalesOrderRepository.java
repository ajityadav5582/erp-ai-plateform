package com.erp.business.sales.salesorder.infrastructure.persistence;

import com.erp.business.sales.salesorder.domain.SalesOrder;
import com.erp.business.sales.salesorder.domain.SalesOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link SalesOrder} aggregate.
 *
 * <p>Every finder is tenant- and company-scoped: the two ids are always the
 * leading parameters, so a query can never leak a row across a company boundary.
 */
public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

    Optional<SalesOrder> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<SalesOrder> findByTenantIdAndCompanyIdAndSoNumber(Long tenantId, Long companyId, String soNumber);

    Page<SalesOrder> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND (o.branchId IS NULL OR o.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesOrder> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesOrder> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                          SalesOrderStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND o.status = :status AND (o.branchId IS NULL OR o.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesOrder> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") SalesOrderStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesOrder> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId,
                                                              Long customerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND o.customerId = :customerId AND (o.branchId IS NULL OR o.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesOrder> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    List<SalesOrder> findByTenantIdAndCompanyIdAndStatusInOrderByIdDesc(Long tenantId, Long companyId,
                                                                        List<SalesOrderStatus> statuses);

    @org.springframework.data.jpa.repository.Query(
            "SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND o.status IN :statuses AND (o.branchId IS NULL OR o.branchId = :branchId) "
            + "ORDER BY o.id DESC")
    List<SalesOrder> findByTenantIdAndCompanyIdAndStatusInAndBranchOrNullOrderByIdDesc(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("statuses") List<SalesOrderStatus> statuses,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);

    boolean existsByTenantIdAndCompanyIdAndSoNumber(Long tenantId, Long companyId, String soNumber);

    @Query("SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND LOWER(o.soNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<SalesOrder> searchByNumber(@Param("tenantId") Long tenantId,
                                    @Param("companyId") Long companyId,
                                    @Param("term") String term,
                                    Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT o FROM SalesOrder o WHERE o.tenantId = :tenantId AND o.companyId = :companyId "
            + "AND LOWER(o.soNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (o.branchId IS NULL OR o.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesOrder> searchByNumberAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);
}
