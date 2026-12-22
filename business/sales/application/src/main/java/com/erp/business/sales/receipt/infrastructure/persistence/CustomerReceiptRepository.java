package com.erp.business.sales.receipt.infrastructure.persistence;

import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link CustomerReceipt} aggregate.
 *
 * <p>Every finder is tenant- and company-scoped: the two ids are always the
 * leading parameters, so a query can never leak a row across a company boundary.
 */
public interface CustomerReceiptRepository extends JpaRepository<CustomerReceipt, Long> {

    Optional<CustomerReceipt> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId AND r.id = :id")
    Optional<CustomerReceipt> findByTenantIdAndCompanyIdAndIdForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    Optional<CustomerReceipt> findByTenantIdAndCompanyIdAndReceiptNumber(
            Long tenantId, Long companyId, String receiptNumber);

    Page<CustomerReceipt> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<CustomerReceipt> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<CustomerReceipt> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                               ReceiptStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<CustomerReceipt> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") ReceiptStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<CustomerReceipt> findByTenantIdAndCompanyIdAndInvoiceId(Long tenantId, Long companyId,
                                                                  Long invoiceId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.invoiceId = :invoiceId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<CustomerReceipt> findByTenantIdAndCompanyIdAndInvoiceIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("invoiceId") Long invoiceId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<CustomerReceipt> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId,
                                                                   Long customerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.customerId = :customerId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<CustomerReceipt> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    List<CustomerReceipt> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId, Long customerId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.customerId = :customerId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    java.util.List<CustomerReceipt> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);

    List<CustomerReceipt> findByTenantIdAndCompanyIdAndInvoiceIdAndStatus(
            Long tenantId, Long companyId, Long invoiceId, ReceiptStatus status);

    boolean existsByTenantIdAndCompanyIdAndReceiptNumber(Long tenantId, Long companyId, String receiptNumber);

    @Query("SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND LOWER(r.receiptNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<CustomerReceipt> searchByNumber(@Param("tenantId") Long tenantId,
                                         @Param("companyId") Long companyId,
                                         @Param("term") String term,
                                         Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND LOWER(r.receiptNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<CustomerReceipt> searchByNumberAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT COALESCE(SUM(r.unallocatedAmount), 0) FROM CustomerReceipt r "
            + "WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.customerId = :customerId AND r.status = 'POSTED' "
            + "AND r.unallocatedAmount > 0")
    java.math.BigDecimal sumUnallocatedAdvancesByCustomer(@Param("tenantId") Long tenantId,
                                                          @Param("companyId") Long companyId,
                                                          @Param("customerId") Long customerId);

    List<CustomerReceipt> findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
            Long tenantId, Long companyId, Long customerId, Long branchId);

    @Query("SELECT r FROM CustomerReceipt r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (:customerId IS NULL OR r.customerId = :customerId) "
            + "AND (:branchId IS NULL OR r.branchId = :branchId)")
    Page<CustomerReceipt> findByFiltersStrict(@Param("tenantId") Long tenantId,
                                              @Param("companyId") Long companyId,
                                              @Param("customerId") Long customerId,
                                              @Param("branchId") Long branchId,
                                              Pageable pageable);
}
