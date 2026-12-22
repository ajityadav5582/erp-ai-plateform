package com.erp.business.inventory.stock;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockOnHandProjection;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.dto.PageRequest;
import com.erp.platform.common.dto.PageResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StockBalanceServiceImpl implements StockBalanceService {

    private final StockBalanceRepository balanceRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final BusinessContextAccessor businessContext;

    @Override
    public Optional<StockBalanceService.StockBalanceResponse> findByItemAndWarehouse(Long itemId, Long warehouseId) {
        Scope scope = resolveScope(itemId, warehouseId);
        if (scope == null) {
            return Optional.empty();
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), warehouseId, itemId, false, null, Pageable.unpaged()
        ).stream().findFirst().map(this::toResponse);
    }

    @Override
    public List<StockBalanceService.StockBalanceResponse> findByItem(Long itemId) {
        Scope scope = resolveScope(itemId, null);
        if (scope == null) {
            return List.of();
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), null, itemId, false, null, Pageable.unpaged()
        ).getContent().stream().map(this::toResponse).toList();
    }

    @Override
    public List<StockBalanceService.StockBalanceResponse> findByWarehouse(Long warehouseId) {
        Scope scope = resolveScope(null, warehouseId);
        if (scope == null) {
            return List.of();
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), warehouseId, null, false, null, Pageable.unpaged()
        ).getContent().stream().map(this::toResponse).toList();
    }

    @Override
    public BigDecimal getOnHand(Long itemId, Long warehouseId) {
        if (itemId == null && warehouseId == null) {
            return BigDecimal.ZERO;
        }
        Scope scope = resolveScope(itemId, warehouseId);
        if (scope == null) {
            return BigDecimal.ZERO;
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), warehouseId, itemId, false, null, Pageable.unpaged()
        ).getContent().stream()
                .map(p -> p.getOnHand() != null ? p.getOnHand() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public BigDecimal getReserved(Long itemId, Long warehouseId) {
        if (itemId == null && warehouseId == null) {
            return BigDecimal.ZERO;
        }
        Scope scope = resolveScope(itemId, warehouseId);
        if (scope == null) {
            return BigDecimal.ZERO;
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), warehouseId, itemId, false, null, Pageable.unpaged()
        ).getContent().stream()
                .map(p -> p.getReserved() != null ? p.getReserved() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public BigDecimal getAvailable(Long itemId, Long warehouseId) {
        if (itemId == null && warehouseId == null) {
            return BigDecimal.ZERO;
        }
        Scope scope = resolveScope(itemId, warehouseId);
        if (scope == null) {
            return BigDecimal.ZERO;
        }
        return balanceRepository.findOnHand(
                scope.tenantId(), scope.companyId(), warehouseId, itemId, false, null, Pageable.unpaged()
        ).getContent().stream()
                .map(p -> p.getAvailable() != null ? p.getAvailable()
                        : p.getOnHand() != null ? p.getOnHand() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public PageResponse<StockBalanceService.StockBalanceResponse> findAll(PageRequest pageRequest) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        org.springframework.data.domain.Pageable pageable =
                org.springframework.data.domain.PageRequest.of(
                        pageRequest.getPageOrDefault(),
                        pageRequest.getSizeOrDefault(),
                        org.springframework.data.domain.Sort.by(
                                pageRequest.getSorts().stream()
                                        .map(s -> org.springframework.data.domain.Sort.Order.by(s.property()))
                                        .toArray(org.springframework.data.domain.Sort.Order[]::new)
                        )
                );
        var page = balanceRepository.findOnHand(
                tenantId, companyId, null, null, false, null, pageable
        );
        List<StockBalanceService.StockBalanceResponse> content =
                page.getContent().stream().map(this::toResponse).toList();
        return PageResponse.of(
                content,
                new PageResponse.Pagination(
                        page.getNumber(),
                        page.getSize(),
                        page.getTotalElements(),
                        page.getTotalPages(),
                        page.isFirst(),
                        page.isLast()
                )
        );
    }

    private Scope resolveScope(Long itemId, Long warehouseId) {
        try {
            if (businessContext.findCompanyId() != null) {
                return new Scope(businessContext.getTenantId(), businessContext.findCompanyId());
            }
        } catch (IllegalStateException ignored) {
            // no active company context; fall back to warehouse/item ownership
        }
        if (warehouseId != null) {
            Warehouse warehouse = warehouseRepository.findById(warehouseId).orElse(null);
            if (warehouse != null) {
                return new Scope(warehouse.getTenantId(), warehouse.getCompanyId());
            }
        }
        if (itemId != null) {
            Item item = itemRepository.findById(itemId).orElse(null);
            if (item != null) {
                return new Scope(item.getTenantId(), item.getCompanyId());
            }
        }
        return null;
    }

    private record Scope(Long tenantId, Long companyId) {
    }

    private StockBalanceService.StockBalanceResponse toResponse(StockOnHandProjection p) {
        BigDecimal onHand = p.getOnHand() != null ? p.getOnHand() : BigDecimal.ZERO;
        BigDecimal reserved = p.getReserved() != null ? p.getReserved() : BigDecimal.ZERO;
        BigDecimal available = p.getAvailable() != null ? p.getAvailable() : onHand.subtract(reserved);
        return new StockBalanceResponseImpl(p, onHand, reserved, available);
    }

    private static final class StockBalanceResponseImpl implements StockBalanceService.StockBalanceResponse {

        private final StockOnHandProjection p;
        private final BigDecimal onHand;
        private final BigDecimal reserved;
        private final BigDecimal available;

        StockBalanceResponseImpl(
                StockOnHandProjection p,
                BigDecimal onHand,
                BigDecimal reserved,
                BigDecimal available
        ) {
            this.p = p;
            this.onHand = onHand;
            this.reserved = reserved;
            this.available = available;
        }

        @Override
        public Long getId() {
            return null;
        }

        @Override
        public Long getItemId() {
            return p.getItemId();
        }

        @Override
        public String getItemCode() {
            return p.getSku();
        }

        @Override
        public String getItemName() {
            return p.getItemName();
        }

        @Override
        public Long getWarehouseId() {
            return p.getWarehouseId();
        }

        @Override
        public String getWarehouseCode() {
            return p.getWarehouseCode();
        }

        @Override
        public String getWarehouseName() {
            return p.getWarehouseName();
        }

        @Override
        public Long getUnitId() {
            return p.getUnitId();
        }

        @Override
        public String getUnitCode() {
            return p.getUnitCode();
        }

        @Override
        public BigDecimal getOnHandQuantity() {
            return onHand;
        }

        @Override
        public BigDecimal getReservedQuantity() {
            return reserved;
        }

        @Override
        public BigDecimal getAvailableQuantity() {
            return available;
        }

        @Override
        public BigDecimal getMinStockLevel() {
            return null;
        }

        @Override
        public BigDecimal getReorderLevel() {
            return null;
        }

        @Override
        public BigDecimal getReorderQuantity() {
            return null;
        }
    }
}