package com.erp.business.procurement.purchasereturn.infrastructure.persistence;

import com.erp.business.procurement.purchasereturn.domain.PurchaseReturn;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturnStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PurchaseReturnRepository extends JpaRepository<PurchaseReturn, Long> {

    Optional<PurchaseReturn> findByTenantIdAndCompanyIdAndId(
            Long tenantId, Long companyId, Long id);

    @Query("SELECT r FROM PurchaseReturn r LEFT JOIN FETCH r.lines "
         + "WHERE r.tenantId = :tenantId AND r.companyId = :companyId AND r.id = :id")
    Optional<PurchaseReturn> findWithLinesByTenantIdAndCompanyIdAndId(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    default Optional<PurchaseReturn> findWithLinesById(Long tenantId, Long companyId, Long id) {
        return findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, id);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId "
         + "AND r.companyId = :companyId AND r.id = :id")
    Optional<PurchaseReturn> findByIdForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    Optional<PurchaseReturn> findByTenantIdAndCompanyIdAndDebitNoteNumber(
            Long tenantId, Long companyId, String debitNoteNumber);

    Page<PurchaseReturn> findByTenantIdAndCompanyId(
            Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    Page<PurchaseReturn> findInScopeByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PurchaseReturn> findByTenantIdAndCompanyIdAndStatus(
            Long tenantId, Long companyId, PurchaseReturnStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseReturn> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") com.erp.business.procurement.purchasereturn.domain.PurchaseReturnStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PurchaseReturn> findByTenantIdAndCompanyIdAndPurchaseInvoiceId(
            Long tenantId, Long companyId, Long purchaseInvoiceId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.purchaseInvoiceId = :purchaseInvoiceId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseReturn> findByTenantIdAndCompanyIdAndPurchaseInvoiceIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("purchaseInvoiceId") Long purchaseInvoiceId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PurchaseReturn> findByTenantIdAndCompanyIdAndSupplierId(
            Long tenantId, Long companyId, Long supplierId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.supplierId = :supplierId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseReturn> findByTenantIdAndCompanyIdAndSupplierIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("supplierId") Long supplierId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    java.util.List<PurchaseReturn> findByTenantIdAndCompanyIdAndSupplierId(
            Long tenantId, Long companyId, Long supplierId);

    @Query("SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
         + "AND (LOWER(r.debitNoteNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierName) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierCode) LIKE LOWER(CONCAT('%', :term, '%')))")
    Page<PurchaseReturn> searchByTerm(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("term") String term,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (LOWER(r.debitNoteNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(r.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(r.supplierName) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(r.supplierCode) LIKE LOWER(CONCAT('%', :term, '%'))) "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    Page<PurchaseReturn> searchByTermAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
         + "AND r.status = :status "
         + "AND (LOWER(r.debitNoteNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierName) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierCode) LIKE LOWER(CONCAT('%', :term, '%')))")
    Page<PurchaseReturn> searchByTermAndStatus(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("status") PurchaseReturnStatus status,
            @Param("term") String term,
            Pageable pageable);

    @Query("SELECT r FROM PurchaseReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
         + "AND r.status = :status "
         + "AND (LOWER(r.debitNoteNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierName) LIKE LOWER(CONCAT('%', :term, '%')) "
         + "OR LOWER(r.supplierCode) LIKE LOWER(CONCAT('%', :term, '%'))) "
         + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    Page<PurchaseReturn> searchByTermAndStatusAndBranchOrNull(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("status") PurchaseReturnStatus status,
            @Param("term") String term,
            @Param("branchId") Long branchId,
            Pageable pageable);

    @Query("SELECT r.debitNoteNumber FROM PurchaseReturn r "
         + "WHERE r.tenantId = :tenantId AND r.companyId = :companyId")
    java.util.List<String> findAllDebitNoteNumbers(@Param("tenantId") Long tenantId,
                                                   @Param("companyId") Long companyId);
}

