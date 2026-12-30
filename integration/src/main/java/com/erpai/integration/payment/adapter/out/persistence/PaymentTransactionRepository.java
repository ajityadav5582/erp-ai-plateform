package com.erpai.integration.payment.adapter.out.persistence;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erpai.integration.payment.domain.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentTransaction> findByTenantIdAndCompanyIdAndInternalRef(Long tenantId, Long companyId, String internalRef);

    Optional<PaymentTransaction> findByInternalRef(String internalRef);

    Optional<PaymentTransaction> findByProviderAndProviderRef(PaymentProviderType provider, String providerRef);

    /**
     * Atomically transitions a transaction from {@code INITIATED} or {@code PENDING} to a terminal/next
     * state, returning the number of rows updated ({@code 1} for the winning caller, {@code 0} if already
     * transitioned concurrently by another webhook, manual recheck, or scheduled reconciler).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE payment_transactions
            SET status = :targetStatus,
                verified_at = :verifiedAt,
                provider_ref = COALESCE(:providerRef, provider_ref),
                raw_response_sanitized = COALESCE(CAST(:rawResponse AS jsonb), raw_response_sanitized),
                updated_at = NOW()
            WHERE id = :id
              AND status IN ('INITIATED', 'PENDING')
            """, nativeQuery = true)
    int transitionPendingTransaction(
            @Param("id") Long id,
            @Param("targetStatus") String targetStatus,
            @Param("verifiedAt") Instant verifiedAt,
            @Param("providerRef") String providerRef,
            @Param("rawResponse") String rawResponse);

    /**
     * Fetches up to {@code :limit} stale {@code INITIATED}/{@code PENDING} dynamic-gateway transactions
     * created before {@code :cutoff} using {@code FOR UPDATE SKIP LOCKED} so concurrent scheduler instances
     * never process the same row twice. Excludes {@code BANK_TRANSFER} and effective {@code STATIC_QR} configs.
     */
    @Query(value = """
            SELECT pt.*
            FROM payment_transactions pt
            WHERE pt.status IN ('INITIATED', 'PENDING')
              AND pt.created_at < :cutoff
              AND pt.provider NOT IN ('BANK_TRANSFER', 'STATIC_QR')
              AND COALESCE((
                  SELECT tpc.qr_mode
                  FROM tenant_payment_configs tpc
                  WHERE tpc.tenant_id = pt.tenant_id
                    AND tpc.company_id = pt.company_id
                    AND tpc.provider = pt.provider
                    AND (tpc.branch_id = pt.branch_id OR tpc.branch_id IS NULL)
                  ORDER BY CASE WHEN tpc.branch_id IS NOT NULL THEN 0 ELSE 1 END
                  LIMIT 1
              ), 'DYNAMIC_API') <> 'STATIC_QR'
            ORDER BY pt.created_at ASC
            LIMIT :limit
            FOR UPDATE OF pt SKIP LOCKED
            """, nativeQuery = true)
    List<PaymentTransaction> fetchPendingDynamicForReconciliation(
            @Param("cutoff") Instant cutoff,
            @Param("limit") int limit);
}
