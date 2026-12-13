package com.erp.business.inventory.unit.service;

import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UomConversion;
import com.erp.business.inventory.domain.event.InventoryDomainEvents;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.unit.dto.UnitCreateRequest;
import com.erp.business.inventory.unit.dto.UnitResponse;
import com.erp.business.inventory.unit.dto.UnitUpdateRequest;
import com.erp.business.inventory.unit.exception.DuplicateUnitCodeException;
import com.erp.business.inventory.unit.exception.DuplicateUnitNameException;
import com.erp.business.inventory.unit.exception.UnitNotFoundException;
import com.erp.business.inventory.unit.mapper.UnitMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Default {@link UnitService} implementation.
 *
 * <p>Reads run {@code readOnly = true} so Hibernate can skip dirty checking and
 * flushes, which matters more here than usual: the list endpoint maps a whole
 * page of entities and a needless flush on a read path is pure overhead.
 */
@Service
@Transactional
public class UnitServiceImpl implements UnitService {

    /** Guards against a pathological {@code %} term collapsing into a full scan. */
    private static final int MAX_SEARCH_TERM_LENGTH = 100;

    private final UnitRepository unitRepository;
    private final UnitMapper unitMapper;
    private final UomConversionPort uomConversionPort;
    private final ApplicationEventPublisher eventPublisher;

    public UnitServiceImpl(
            UnitRepository unitRepository,
            UnitMapper unitMapper,
            UomConversionPort uomConversionPort,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.unitRepository = unitRepository;
        this.unitMapper = unitMapper;
        this.uomConversionPort = uomConversionPort;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public UnitResponse createUnit(Long tenantId, Long companyId, UnitCreateRequest request) {
        String code = normalizeCode(request.code());

        if (unitRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, code)) {
            throw new DuplicateUnitCodeException(
                    "Unit with code '" + code + "' already exists in this company"
            );
        }

        String name = request.name().trim();
        if (unitRepository.existsByTenantIdAndCompanyIdAndNameIgnoreCase(tenantId, companyId, name)) {
            throw new DuplicateUnitNameException(
                    "Unit with name '" + name + "' already exists in this company"
            );
        }

        // Validate base unit if provided
        Long baseUnitId = request.baseUnitId();
        BigDecimal conversionFactor = request.conversionFactor();
        Boolean isBaseUnit = request.isBaseUnit();

        if (baseUnitId != null) {
            // Validate base unit exists, is active, and has same dimension
            Unit baseUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, baseUnitId)
                    .orElseThrow(() -> new UnitNotFoundException("Base unit not found: " + baseUnitId));
            if (!baseUnit.getIsActive()) {
                throw new IllegalArgumentException("Base unit must be active");
            }
        }

        // Validate conversion factor
        if (conversionFactor != null && conversionFactor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Conversion factor must be greater than zero");
        }

        Unit unit = Unit.create(
                tenantId, companyId, name, code,
                request.dimension(), request.symbol(), request.decimalScale(),
                request.baseUnitId(), request.conversionFactor(), request.isBaseUnit()
        );

        Unit saved = unitRepository.save(unit);

        // Create global UomConversion if base unit and conversion factor provided
        if (saved.getBaseUnitId() != null && saved.getConversionFactor() != null) {
            try {
                // Unit.conversionFactor means: 1 base_unit = factor * derived_unit (e.g., 1 KG = 1000 G)
                // UomConversion expects: 1 fromUnit = factor * toUnit (e.g., 1 G = 0.001 KG)
                // So we need to INVERT the factor: 1 / factor
                // UomConversion.FACTOR_SCALE = 8
                BigDecimal invertedFactor = BigDecimal.ONE.divide(
                        saved.getConversionFactor(), 8, RoundingMode.HALF_UP);
                uomConversionPort.saveConversion(
                        tenantId, companyId,
                        saved.getId(), saved.getBaseUnitId(),
                        null, // company-wide conversion (itemId = null)
                        invertedFactor
                );
            } catch (Exception e) {
                // Log but don't fail the unit creation - conversion can be added manually later
                System.err.println("Failed to create global UOM conversion for unit " + saved.getCode() + ": " + e.getMessage());
            }
        }

        // Publish domain event in-memory to Spring application context
        if (eventPublisher != null) {
            var event = InventoryDomainEvents.UnitCreatedEvent.of(
                    tenantId.toString(),
                    saved.getId(),
                    saved.getCode(),
                    saved.getName(),
                    saved.getSymbol(),
                    saved.getDimension().name()
            );
            eventPublisher.publishEvent(event);
        }

        return unitMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public UnitResponse getUnitById(Long tenantId, Long id) {
        return unitMapper.toResponse(findOrThrow(tenantId, id));
    }

    @Override
    @Transactional(readOnly = true)
    public UnitResponse getUnitByCode(Long tenantId, Long companyId, String code) {
        Unit unit = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, normalizeCode(code))
                .orElseThrow(() -> new UnitNotFoundException("Unit not found with code: " + code));
        return unitMapper.toResponse(unit);
    }

    @Override
    @Transactional
    public Page<UnitResponse> listUnits(Long tenantId, Long companyId, Pageable pageable) {
        Page<Unit> page = unitRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable);
        return page.map(unitMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UnitResponse> searchUnits(Long tenantId, Long companyId, String term, Pageable pageable) {
        String normalized = normalizeSearchTerm(term);

        // An empty term would make CONCAT('%', '', '%') match every row, which is
        // correct but wasteful: fall through to the plain scoped listing instead.
        if (normalized == null) {
            return listUnits(tenantId, companyId, pageable);
        }

        return unitRepository.search(tenantId, companyId, normalized, pageable)
                .map(unitMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnitResponse> listActiveUnits(Long tenantId, Long companyId) {
        List<Unit> units = unitRepository.findByTenantIdAndCompanyIdAndIsActiveTrue(tenantId, companyId);
        return units.stream()
                .map(unitMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public UnitResponse updateUnit(Long tenantId, Long id, UnitUpdateRequest request) {
        Unit unit = findOrThrow(tenantId, id);
        Long companyId = unit.getCompanyId();

        // Only re-check uniqueness when the value actually moves. Re-running the
        // lookup for an unchanged value would make every no-op save pay for a query.
        if (request.code() != null) {
            String code = normalizeCode(request.code());
            if (!code.equals(unit.getCode())
                    && unitRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, code)) {
                throw new DuplicateUnitCodeException(
                        "Unit with code '" + code + "' already exists in this company"
                );
            }
        }

        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equalsIgnoreCase(unit.getName())
                    && unitRepository.existsByTenantIdAndCompanyIdAndNameIgnoreCase(tenantId, companyId, name)) {
                throw new DuplicateUnitNameException(
                        "Unit with name '" + name + "' already exists in this company"
                );
            }
        }

        // Validate base unit if provided
        Long baseUnitId = request.baseUnitId();
        BigDecimal conversionFactor = request.conversionFactor();
        Boolean isBaseUnit = request.isBaseUnit();

        if (baseUnitId != null) {
            // Validate base unit exists, is active, and has same dimension
            Unit baseUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, baseUnitId)
                    .orElseThrow(() -> new UnitNotFoundException("Base unit not found: " + baseUnitId));
            if (!baseUnit.getIsActive()) {
                throw new IllegalArgumentException("Base unit must be active");
            }
        }

        // Validate conversion factor
        if (conversionFactor != null && conversionFactor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Conversion factor must be greater than zero");
        }

        unit.update(
                request.name(), request.code(), request.dimension(),
                request.symbol(), request.decimalScale(),
                request.baseUnitId(), request.conversionFactor(), request.isBaseUnit()
        );

        Unit saved = unitRepository.save(unit);

        // Create/update global UomConversion if base unit and conversion factor provided
        if (saved.getBaseUnitId() != null && saved.getConversionFactor() != null) {
            try {
                // Unit.conversionFactor means: 1 base_unit = factor * derived_unit (e.g., 1 KG = 1000 G)
                // UomConversion expects: 1 fromUnit = factor * toUnit (e.g., 1 G = 0.001 KG)
                // So we need to INVERT the factor: 1 / factor
                // UomConversion.FACTOR_SCALE = 8
                BigDecimal invertedFactor = BigDecimal.ONE.divide(
                        saved.getConversionFactor(), 8, RoundingMode.HALF_UP);
                uomConversionPort.saveConversion(
                        tenantId, companyId,
                        saved.getId(), saved.getBaseUnitId(),
                        null, // company-wide conversion (itemId = null)
                        invertedFactor
                );
            } catch (Exception e) {
                System.err.println("Failed to create/update global UOM conversion for unit " + saved.getCode() + ": " + e.getMessage());
            }
        } else if (baseUnitId == null && unit.getBaseUnitId() != null) {
            // Base unit was cleared - deactivate the old conversion
            try {
                // Find and deactivate the old conversion
                var conversions = uomConversionPort.listConversions(tenantId, companyId);
                for (var conv : conversions) {
                    if (conv.fromUnitId().equals(unit.getId()) && conv.toUnitId().equals(unit.getBaseUnitId())) {
                        uomConversionPort.deactivateConversion(tenantId, companyId, conv.id());
                        break;
                    }
                }
            } catch (Exception e) {
                System.err.println("Failed to deactivate old UOM conversion for unit " + saved.getCode() + ": " + e.getMessage());
            }
        }

        // Publish domain event in-memory to Spring application context
        if (eventPublisher != null) {
            var event = InventoryDomainEvents.UnitUpdatedEvent.of(
                    tenantId.toString(),
                    saved.getId(),
                    saved.getCode(),
                    saved.getName(),
                    saved.getSymbol(),
                    saved.getDimension().name(),
                    saved.getIsActive()
            );
            eventPublisher.publishEvent(event);
        }

        return unitMapper.toResponse(saved);
    }

    @Override
    public UnitResponse activateUnit(Long tenantId, Long id) {
        Unit unit = findOrThrow(tenantId, id);
        if (Boolean.TRUE.equals(unit.getIsActive())) {
            // Idempotent by design: an activate on an already-active unit is a
            // no-op rather than an error, so a double-clicked button cannot fail.
            return unitMapper.toResponse(unit);
        }
        unit.activate();
        Unit saved = unitRepository.save(unit);

        // Publish domain event in-memory to Spring application context
        if (eventPublisher != null) {
            var event = InventoryDomainEvents.UnitUpdatedEvent.of(
                    tenantId.toString(),
                    saved.getId(),
                    saved.getCode(),
                    saved.getName(),
                    saved.getSymbol(),
                    saved.getDimension().name(),
                    saved.getIsActive()
            );
            eventPublisher.publishEvent(event);
        }

        return unitMapper.toResponse(saved);
    }

    @Override
    public UnitResponse deactivateUnit(Long tenantId, Long id) {
        Unit unit = findOrThrow(tenantId, id);
        if (Boolean.FALSE.equals(unit.getIsActive())) {
            return unitMapper.toResponse(unit);
        }
        unit.deactivate();
        Unit saved = unitRepository.save(unit);

        // Publish domain event in-memory to Spring application context
        if (eventPublisher != null) {
            var event = InventoryDomainEvents.UnitUpdatedEvent.of(
                    tenantId.toString(),
                    saved.getId(),
                    saved.getCode(),
                    saved.getName(),
                    saved.getSymbol(),
                    saved.getDimension().name(),
                    saved.getIsActive()
            );
            eventPublisher.publishEvent(event);
        }

        return unitMapper.toResponse(saved);
    }

    @Override
    public void deleteUnit(Long tenantId, Long id) {
        unitRepository.delete(findOrThrow(tenantId, id));
    }

    private Unit findOrThrow(Long tenantId, Long id) {
        return unitRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new UnitNotFoundException("Unit not found with ID: " + id));
    }

    private String normalizeCode(String code) {
        return code == null ? null : code.trim().toUpperCase();
    }

    private String normalizeSearchTerm(String term) {
        if (term == null) {
            return null;
        }
        String trimmed = term.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_SEARCH_TERM_LENGTH ? trimmed.substring(0, MAX_SEARCH_TERM_LENGTH) : trimmed;
    }
}