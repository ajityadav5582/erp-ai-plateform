package com.erp.business.sales.receipt.infrastructure.persistence;

import com.erp.business.sales.receipt.domain.CustomerReceiptAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Persistence access to customer receipt allocations.
 */
public interface CustomerReceiptAllocationRepository extends JpaRepository<CustomerReceiptAllocation, Long> {

    @Query("SELECT a FROM CustomerReceiptAllocation a WHERE a.tenantId = :tenantId "
         + "AND a.companyId = :companyId AND a.receipt.id = :receiptId")
    List<CustomerReceiptAllocation> findByReceiptId(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("receiptId") Long receiptId);

    @Query("SELECT a FROM CustomerReceiptAllocation a WHERE a.tenantId = :tenantId "
         + "AND a.companyId = :companyId AND a.salesInvoiceId = :salesInvoiceId")
    List<CustomerReceiptAllocation> findBySalesInvoiceId(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("salesInvoiceId") Long salesInvoiceId);
}

