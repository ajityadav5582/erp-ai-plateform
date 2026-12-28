package com.erp.business.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Per-(tenant, company) monotonic counter for non-reusable in-store {@code 20...} EAN-13 barcodes.
 */
@Entity
@Table(name = "barcode_sequences")
@IdClass(BarcodeSequenceId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BarcodeSequence {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Id
    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public static BarcodeSequence init(Long tenantId, Long companyId) {
        BarcodeSequence seq = new BarcodeSequence();
        seq.tenantId = tenantId;
        seq.companyId = companyId;
        seq.nextSeq = 1L;
        seq.updatedAt = Instant.now();
        return seq;
    }

    public long consumeAndAdvance() {
        long current = this.nextSeq != null ? this.nextSeq : 1L;
        this.nextSeq = current + 1L;
        this.updatedAt = Instant.now();
        return current;
    }
}
