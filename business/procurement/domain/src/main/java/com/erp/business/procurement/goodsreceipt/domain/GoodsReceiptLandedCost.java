package com.erp.business.procurement.goodsreceipt.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(
        name = "goods_receipt_landed_costs",
        indexes = {
                @Index(name = "idx_gr_landed_costs_receipt", columnList = "tenant_id, company_id, goods_receipt_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
public class GoodsReceiptLandedCost extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @NotNull
    @Column(name = "goods_receipt_id", nullable = false)
    private Long goodsReceiptId;

    @NotBlank
    @Column(name = "charge_type", nullable = false, length = 50)
    private String chargeType;

    @NotNull
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "vendor_id")
    private Long vendorId;

    @Column(name = "vendor_name")
    private String vendorName;

    @Column(name = "reference_number", length = 100)
    private String referenceNumber;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    public static GoodsReceiptLandedCost create(Long tenantId, Long companyId,
                                                Long goodsReceiptId, String chargeType,
                                                BigDecimal amount, Long vendorId,
                                                String vendorName, String referenceNumber,
                                                String description) {
        GoodsReceiptLandedCost cost = GoodsReceiptLandedCost.builder()
                .goodsReceiptId(goodsReceiptId)
                .chargeType(chargeType)
                .amount(amount != null ? amount.setScale(4, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .vendorId(vendorId)
                .vendorName(vendorName)
                .referenceNumber(referenceNumber)
                .description(description)
                .build();
        cost.assignScope(tenantId, companyId);
        return cost;
    }
}

