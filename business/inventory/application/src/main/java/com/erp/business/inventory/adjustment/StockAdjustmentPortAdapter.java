package com.erp.business.inventory.adjustment;

import com.erp.business.inventory.adjustment.dto.CreateStockAdjustmentRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentLineRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentResponse;
import com.erp.business.inventory.domain.AdjustmentType;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockAdjustmentReason;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.interfaces.stock.StockAdjustmentPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Adapter implementing {@link StockAdjustmentPort} on top of {@link StockAdjustmentService}
 * so external modules (e.g., Fuel tank dip reconciliation) can post stock adjustments
 * without coupling to Inventory internals.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class StockAdjustmentPortAdapter implements StockAdjustmentPort {

    private final StockAdjustmentService stockAdjustmentService;
    private final ItemRepository itemRepository;

    @Override
    public Long createAndPostAdjustment(Long tenantId, Long companyId, AdjustmentRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Adjustment request is required");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("At least one adjustment line is required");
        }

        StockAdjustmentReason reason = parseReason(request.reason());
        List<StockAdjustmentLineRequest> lines = request.lines().stream()
                .map(line -> toLineRequest(tenantId, companyId, line))
                .toList();

        CreateStockAdjustmentRequest createRequest = new CreateStockAdjustmentRequest(
                request.warehouseId(),
                request.adjustmentDate(),
                reason,
                request.notes(),
                lines,
                request.fiscalYearId()
        );

        StockAdjustmentResponse created = stockAdjustmentService.createAdjustment(tenantId, companyId, createRequest);
        StockAdjustmentResponse posted = stockAdjustmentService.postAdjustment(tenantId, companyId, created.id());
        return posted.id();
    }

    private StockAdjustmentLineRequest toLineRequest(Long tenantId, Long companyId, AdjustmentLine line) {
        Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, line.itemId())
                .orElseThrow(() -> new IllegalArgumentException("Item not found with ID: " + line.itemId()));
        if (item.getUom() == null || item.getUom().getId() == null) {
            throw new IllegalStateException("Item " + item.getId() + " does not have a primary UOM configured");
        }
        AdjustmentType adjustmentType = AdjustmentType.valueOf(line.adjustmentType().trim().toUpperCase(Locale.ROOT));
        return new StockAdjustmentLineRequest(
                item.getId(),
                item.getUom().getId(),
                adjustmentType,
                line.quantity(),
                line.unitCost(),
                line.notes()
        );
    }

    private StockAdjustmentReason parseReason(String rawReason) {
        if (rawReason == null || rawReason.isBlank()) {
            return StockAdjustmentReason.STOCK_TAKE_DISCREPANCY;
        }
        return StockAdjustmentReason.valueOf(rawReason.trim().toUpperCase(Locale.ROOT));
    }
}
