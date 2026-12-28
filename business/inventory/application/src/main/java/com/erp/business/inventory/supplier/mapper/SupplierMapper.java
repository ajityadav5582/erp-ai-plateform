package com.erp.business.inventory.supplier.mapper;

import com.erp.business.inventory.domain.Supplier;
import com.erp.business.inventory.supplier.dto.SupplierResponse;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
public class SupplierMapper {

    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    public SupplierResponse toResponse(Supplier supplier) {
        return toResponse(supplier, ZERO_MONEY, 0L);
    }

    public SupplierResponse toResponse(Supplier supplier, BigDecimal over180Balance, Long over180BillCount) {
        BigDecimal safeBalance = over180Balance != null
                ? over180Balance.setScale(2, RoundingMode.HALF_UP)
                : ZERO_MONEY;
        Long safeCount = over180BillCount != null ? over180BillCount : 0L;
        return new SupplierResponse(
                supplier.getId(),
                supplier.getTenantId(),
                supplier.getCompanyId(),
                supplier.getName(),
                supplier.getCode(),
                supplier.getType(),
                supplier.getEmail(),
                supplier.getPhone(),
                supplier.getAddress(),
                supplier.getTaxId(),
                supplier.getPaymentTermsDays(),
                supplier.getCurrency(),
                supplier.getVatRegistrationStatus(),
                supplier.getVatRegistrationNumber(),
                supplier.getVatEffectiveFrom(),
                supplier.getVatEffectiveTo(),
                supplier.getIsActive(),
                toLocalDateTime(supplier.getCreatedAt()),
                toLocalDateTime(supplier.getUpdatedAt()),
                supplier.getCreatedBy(),
                supplier.getUpdatedBy(),
                supplier.getVersion(),
                safeBalance,
                safeCount
        );
    }

    private LocalDateTime toLocalDateTime(Instant instant) {
        return instant != null ? LocalDateTime.ofInstant(instant, ZoneId.systemDefault()) : null;
    }
}
