package com.erp.business.inventory.uom.service;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UomConversion;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.UomConversionRepository;
import com.erp.business.inventory.interfaces.uom.UomConversionDto;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.items.exception.ItemNotFoundException;
import com.erp.business.inventory.unit.exception.UnitNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UomConversionServiceImpl implements UomConversionPort {

    private static final int RECIPE_EXPLOSION_SCALE = 6;
    private static final int INTERMEDIATE_DIVISION_SCALE = 12;

    private final UomConversionRepository conversionRepository;
    private final UnitRepository unitRepository;
    private final ItemRepository itemRepository;

    @Override
    public BigDecimal convert(Long tenantId, Long companyId, Long itemId,
                              Long fromUnitId, Long toUnitId, BigDecimal qty) {
        return convert(tenantId, companyId, itemId, fromUnitId, toUnitId, qty, false);
    }

    @Override
    public BigDecimal convert(Long tenantId, Long companyId, Long itemId,
                              Long fromUnitId, Long toUnitId, BigDecimal qty, boolean forRecipeExplosion) {
        validateScopeAndInputs(tenantId, companyId, fromUnitId, toUnitId, qty);

        if (fromUnitId.equals(toUnitId)) {
            return qty;
        }

        Unit fromUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fromUnitId)
                .orElseThrow(() -> new UnitNotFoundException("Source unit not found: " + fromUnitId));
        Unit toUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, toUnitId)
                .orElseThrow(() -> new UnitNotFoundException("Target unit not found: " + toUnitId));

        BigDecimal rawConverted = tryConvertWithItemOverrides(tenantId, companyId, itemId, fromUnitId, toUnitId, qty)
                .orElseGet(() -> convertAtCompanyLevel(tenantId, companyId, fromUnit, toUnit, qty));

        int targetScale = forRecipeExplosion
                ? RECIPE_EXPLOSION_SCALE
                : (toUnit.getDecimalScale() != null ? toUnit.getDecimalScale() : Unit.DEFAULT_DECIMAL_SCALE);

        return rawConverted.setScale(targetScale, RoundingMode.HALF_UP);
    }

    @Override
    public List<UomConversionDto> listConversions(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            throw new IllegalArgumentException("Tenant and company scope are required");
        }
        return conversionRepository.findAllActiveByCompany(tenantId, companyId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public UomConversionDto saveConversion(Long tenantId, Long companyId,
                                           Long fromUnitId, Long toUnitId,
                                           Long itemId, BigDecimal conversionFactor) {
        if (tenantId == null || companyId == null) {
            throw new IllegalArgumentException("Tenant and company scope are required");
        }
        if (fromUnitId == null || toUnitId == null) {
            throw new IllegalArgumentException("Both source and target unit IDs are required");
        }
        if (fromUnitId.equals(toUnitId)) {
            throw new IllegalArgumentException("Source and target units must be different");
        }

        Unit fromUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fromUnitId)
                .orElseThrow(() -> new UnitNotFoundException("Source unit not found: " + fromUnitId));
        Unit toUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, toUnitId)
                .orElseThrow(() -> new UnitNotFoundException("Target unit not found: " + toUnitId));

        Item item = null;
        if (itemId != null) {
            item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId)
                    .orElseThrow(() -> new ItemNotFoundException("Item not found: " + itemId));
        } else if (fromUnit.getDimension() != toUnit.getDimension()) {
            throw new IllegalArgumentException(String.format(
                    "Cannot define a company-wide conversion between incompatible dimensions: %s (%s) -> %s (%s)",
                    fromUnit.getCode(), fromUnit.getDimension(), toUnit.getCode(), toUnit.getDimension()));
        }

        Optional<UomConversion> existing = conversionRepository
                .findExistingRule(tenantId, companyId, itemId, fromUnitId, toUnitId);

        UomConversion saved;
        if (existing.isPresent()) {
            UomConversion rule = existing.get();
            rule.updateFactor(conversionFactor);
            saved = conversionRepository.save(rule);
        } else {
            UomConversion created = UomConversion.create(tenantId, companyId, fromUnit, toUnit, item, conversionFactor);
            saved = conversionRepository.save(created);
        }
        return toDto(saved);
    }

    @Override
    @Transactional
    public void deactivateConversion(Long tenantId, Long companyId, Long conversionId) {
        UomConversion conversion = conversionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, conversionId)
                .orElseThrow(() -> new IllegalArgumentException("UOM conversion not found: " + conversionId));
        conversion.deactivate();
        conversionRepository.save(conversion);
    }

    private Optional<BigDecimal> tryConvertWithItemOverrides(Long tenantId, Long companyId, Long itemId,
                                                             Long fromUnitId, Long toUnitId, BigDecimal qty) {
        if (itemId == null) {
            return Optional.empty();
        }

        Optional<UomConversion> itemDirect = conversionRepository
                .findActiveItemConversion(tenantId, companyId, itemId, fromUnitId, toUnitId);
        if (itemDirect.isPresent()) {
            return Optional.of(qty.multiply(itemDirect.get().getConversionFactor(), MathContext.DECIMAL128));
        }

        Optional<UomConversion> itemInverse = conversionRepository
                .findActiveItemConversion(tenantId, companyId, itemId, toUnitId, fromUnitId);
        if (itemInverse.isPresent()) {
            return Optional.of(qty.divide(
                    itemInverse.get().getConversionFactor(), INTERMEDIATE_DIVISION_SCALE, RoundingMode.HALF_UP));
        }

        Optional<Item> itemOpt = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId);
        if (itemOpt.isPresent()) {
            Item item = itemOpt.get();
            if (item.getUom() != null && item.getSecondaryUom() != null
                    && item.getConversionFactor() != null
                    && item.getConversionFactor().compareTo(BigDecimal.ZERO) > 0) {
                Long primaryId = item.getUom().getId();
                Long secondaryId = item.getSecondaryUom().getId();
                // fromUnit=secondary (e.g., G), toUnit=primary (e.g., KG):
                // item.conversionFactor means 1 primary = factor * secondary (e.g., 1 KG = 1000 G)
                // We need: qty in secondary -> qty in primary = qty / factor
                if (fromUnitId.equals(secondaryId) && toUnitId.equals(primaryId)) {
                    return Optional.of(qty.divide(
                            item.getConversionFactor(), INTERMEDIATE_DIVISION_SCALE, RoundingMode.HALF_UP));
                }
                // fromUnit=primary (e.g., KG), toUnit=secondary (e.g., G):
                // qty in primary -> qty in secondary = qty * factor
                if (fromUnitId.equals(primaryId) && toUnitId.equals(secondaryId)) {
                    return Optional.of(qty.multiply(item.getConversionFactor(), MathContext.DECIMAL128));
                }
            }
        }
        return Optional.empty();
    }

    private BigDecimal convertAtCompanyLevel(Long tenantId, Long companyId,
                                             Unit fromUnit, Unit toUnit, BigDecimal qty) {
        if (fromUnit.getDimension() != toUnit.getDimension()) {
            throw new IllegalArgumentException(String.format(
                    "Incompatible unit dimensions: cannot convert %s (%s) to %s (%s)",
                    fromUnit.getCode(), fromUnit.getDimension(), toUnit.getCode(), toUnit.getDimension()));
        }

        Optional<UomConversion> direct = conversionRepository
                .findActiveCompanyConversion(tenantId, companyId, fromUnit.getId(), toUnit.getId());
        if (direct.isPresent()) {
            return qty.multiply(direct.get().getConversionFactor(), MathContext.DECIMAL128);
        }

        Optional<UomConversion> inverse = conversionRepository
                .findActiveCompanyConversion(tenantId, companyId, toUnit.getId(), fromUnit.getId());
        if (inverse.isPresent()) {
            return qty.divide(
                    inverse.get().getConversionFactor(), INTERMEDIATE_DIVISION_SCALE, RoundingMode.HALF_UP);
        }

        throw new IllegalArgumentException(String.format(
                "No UOM conversion configured between %s and %s in this company",
                fromUnit.getCode(), toUnit.getCode()));
    }

    private void validateScopeAndInputs(Long tenantId, Long companyId,
                                        Long fromUnitId, Long toUnitId, BigDecimal qty) {
        if (tenantId == null || companyId == null) {
            throw new IllegalArgumentException("Tenant and company scope are required");
        }
        if (fromUnitId == null || toUnitId == null) {
            throw new IllegalArgumentException("Source and target unit IDs are required");
        }
        if (qty == null || qty.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Quantity must be zero or positive");
        }
    }

    private UomConversionDto toDto(UomConversion entity) {
        return new UomConversionDto(
                entity.getId(),
                entity.getTenantId(),
                entity.getCompanyId(),
                entity.getFromUnit().getId(),
                entity.getFromUnit().getCode(),
                entity.getFromUnit().getName(),
                entity.getToUnit().getId(),
                entity.getToUnit().getCode(),
                entity.getToUnit().getName(),
                entity.getItem() != null ? entity.getItem().getId() : null,
                entity.getConversionFactor(),
                entity.getIsActive()
        );
    }
}
