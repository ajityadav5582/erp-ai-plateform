package com.erp.business.inventory.supplier.service;

import com.erp.business.inventory.domain.Supplier;
import com.erp.business.inventory.domain.SupplierType;
import com.erp.business.inventory.supplier.dto.SupplierCreateRequest;
import com.erp.business.inventory.supplier.dto.SupplierResponse;
import com.erp.business.inventory.supplier.dto.SupplierUpdateRequest;
import com.erp.business.inventory.supplier.exception.DuplicateSupplierCodeException;
import com.erp.business.inventory.supplier.exception.DuplicateSupplierNameException;
import com.erp.business.inventory.supplier.exception.SupplierNotFoundException;
import com.erp.business.inventory.supplier.mapper.SupplierMapper;
import com.erp.business.inventory.infrastructure.persistence.SupplierRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class SupplierServiceImpl implements SupplierService {

    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private final SupplierRepository supplierRepository;
    private final SupplierMapper supplierMapper;
    private final JdbcTemplate jdbcTemplate;

    public SupplierServiceImpl(SupplierRepository supplierRepository, SupplierMapper supplierMapper) {
        this(supplierRepository, supplierMapper, null);
    }

    @Autowired
    public SupplierServiceImpl(
            SupplierRepository supplierRepository,
            SupplierMapper supplierMapper,
            @Autowired(required = false) JdbcTemplate jdbcTemplate) {
        this.supplierRepository = supplierRepository;
        this.supplierMapper = supplierMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public SupplierResponse createSupplier(Long tenantId, Long companyId, SupplierCreateRequest request) {
        String code = normalizeCode(request.code());

        if (supplierRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, code)) {
            throw new DuplicateSupplierCodeException(
                    "Supplier with code '" + code + "' already exists in this company"
            );
        }

        String name = request.name().trim();
        if (supplierRepository.existsByTenantIdAndCompanyIdAndName(tenantId, companyId, name)) {
            throw new DuplicateSupplierNameException(
                    "Supplier with name '" + name + "' already exists in this company"
            );
        }

        com.erp.business.inventory.domain.Supplier.VatRegistrationStatus status =
                request.vatRegistrationStatus() != null ? request.vatRegistrationStatus()
                        : com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.UNKNOWN;

        String vatRegNumber = request.vatRegistrationNumber() != null ? request.vatRegistrationNumber().trim() : null;
        if ((vatRegNumber == null || vatRegNumber.isBlank()) && request.taxId() != null && !request.taxId().isBlank()) {
            vatRegNumber = request.taxId().trim();
        }

        if (status == com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.VAT_REGISTERED
                && (vatRegNumber == null || vatRegNumber.isBlank())) {
            throw new IllegalArgumentException("VAT registration number is required for VAT-registered suppliers");
        }
        if (request.vatEffectiveFrom() != null && request.vatEffectiveTo() != null
                && request.vatEffectiveTo().isBefore(request.vatEffectiveFrom())) {
            throw new IllegalArgumentException("VAT effective-to date cannot precede effective-from date");
        }

        com.erp.business.inventory.domain.SupplierType supplierType =
                request.type() != null ? request.type() : com.erp.business.inventory.domain.SupplierType.OTHER;

        Supplier supplier = Supplier.create(
                tenantId, companyId, name, code, supplierType,
                request.email(), request.phone(), request.address(),
                request.taxId(), request.paymentTermsDays(), request.currency()
        );
        supplier.setVatRegistrationStatus(status);
        supplier.setVatRegistrationNumber(vatRegNumber);
        supplier.setVatEffectiveFrom(request.vatEffectiveFrom());
        supplier.setVatEffectiveTo(request.vatEffectiveTo());

        Supplier saved = supplierRepository.save(supplier);
        return supplierMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierResponse getSupplierById(Long tenantId, Long id) {
        Supplier supplier = supplierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new SupplierNotFoundException("Supplier not found with ID: " + id));
        Over180Stats stats = fetchOver180Stats(tenantId, supplier.getCompanyId(), List.of(supplier.getId()))
                .getOrDefault(supplier.getId(), Over180Stats.ZERO);
        return supplierMapper.toResponse(supplier, stats.balance(), stats.billCount());
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierResponse getSupplierByCode(Long tenantId, Long companyId, String code) {
        Supplier supplier = supplierRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, normalizeCode(code))
                .orElseThrow(() -> new SupplierNotFoundException(
                        "Supplier not found with code: " + code
                ));
        Over180Stats stats = fetchOver180Stats(tenantId, companyId, List.of(supplier.getId()))
                .getOrDefault(supplier.getId(), Over180Stats.ZERO);
        return supplierMapper.toResponse(supplier, stats.balance(), stats.billCount());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SupplierResponse> listSuppliers(Long tenantId, Long companyId, Pageable pageable) {
        Page<Supplier> suppliersPage = supplierRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable);
        List<Long> supplierIds = suppliersPage.getContent().stream()
                .map(Supplier::getId)
                .toList();
        Map<Long, Over180Stats> over180BySupplier = fetchOver180Stats(tenantId, companyId, supplierIds);
        return suppliersPage.map(supplier -> {
            Over180Stats stats = over180BySupplier.getOrDefault(supplier.getId(), Over180Stats.ZERO);
            return supplierMapper.toResponse(supplier, stats.balance(), stats.billCount());
        });
    }

    @Override
    public SupplierResponse updateSupplier(Long tenantId, Long id, SupplierUpdateRequest request) {
        Supplier supplier = supplierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new SupplierNotFoundException("Supplier not found with ID: " + id));

        Long companyId = supplier.getCompanyId();

        if (request.code() != null) {
            String code = normalizeCode(request.code());
            if (!code.equals(supplier.getCode())
                    && supplierRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, code)) {
                throw new DuplicateSupplierCodeException(
                        "Supplier with code '" + code + "' already exists in this company"
                );
            }
        }

        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equalsIgnoreCase(supplier.getName())
                    && supplierRepository.existsByTenantIdAndCompanyIdAndName(tenantId, companyId, name)) {
                throw new DuplicateSupplierNameException(
                        "Supplier with name '" + name + "' already exists in this company"
                );
            }
        }

        supplier.update(
                request.name(), request.code(), request.type(),
                request.email(), request.phone(), request.address(),
                request.taxId(), request.paymentTermsDays(), request.currency()
        );

        if (request.vatRegistrationStatus() != null) {
            String effectiveVatNumber = request.vatRegistrationNumber() != null && !request.vatRegistrationNumber().isBlank()
                    ? request.vatRegistrationNumber().trim()
                    : supplier.getVatRegistrationNumber();
            if (effectiveVatNumber == null || effectiveVatNumber.isBlank()) {
                String effectiveTaxId = request.taxId() != null && !request.taxId().isBlank()
                        ? request.taxId().trim()
                        : supplier.getTaxId();
                if (effectiveTaxId != null && !effectiveTaxId.isBlank()) {
                    effectiveVatNumber = effectiveTaxId.trim();
                }
            }
            if (request.vatRegistrationStatus() == com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.VAT_REGISTERED
                    && (effectiveVatNumber == null || effectiveVatNumber.isBlank())) {
                throw new IllegalArgumentException("VAT registration number is required for VAT-registered suppliers");
            }
            supplier.setVatRegistrationStatus(request.vatRegistrationStatus());
            if (effectiveVatNumber != null && !effectiveVatNumber.isBlank()) {
                supplier.setVatRegistrationNumber(effectiveVatNumber);
            }
        }
        if (request.vatRegistrationNumber() != null) {
            supplier.setVatRegistrationNumber(request.vatRegistrationNumber().trim());
        }
        if (request.vatEffectiveFrom() != null) {
            supplier.setVatEffectiveFrom(request.vatEffectiveFrom());
        }
        if (request.vatEffectiveTo() != null) {
            if (supplier.getVatEffectiveFrom() != null && request.vatEffectiveTo().isBefore(supplier.getVatEffectiveFrom())) {
                throw new IllegalArgumentException("VAT effective-to date cannot precede effective-from date");
            }
            supplier.setVatEffectiveTo(request.vatEffectiveTo());
        }

        return supplierMapper.toResponse(supplierRepository.save(supplier));
    }

    @Override
    public SupplierResponse activateSupplier(Long tenantId, Long id) {
        Supplier supplier = supplierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new SupplierNotFoundException("Supplier not found with ID: " + id));
        if (Boolean.TRUE.equals(supplier.getIsActive())) {
            return supplierMapper.toResponse(supplier);
        }
        supplier.activate();
        return supplierMapper.toResponse(supplierRepository.save(supplier));
    }

    @Override
    public SupplierResponse deactivateSupplier(Long tenantId, Long id) {
        Supplier supplier = supplierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new SupplierNotFoundException("Supplier not found with ID: " + id));
        if (Boolean.FALSE.equals(supplier.getIsActive())) {
            return supplierMapper.toResponse(supplier);
        }
        supplier.deactivate();
        return supplierMapper.toResponse(supplierRepository.save(supplier));
    }

    @Override
    public void deleteSupplier(Long tenantId, Long id) {
        Supplier supplier = supplierRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new SupplierNotFoundException("Supplier not found with ID: " + id));
        supplierRepository.delete(supplier);
    }

    private Map<Long, Over180Stats> fetchOver180Stats(Long tenantId, Long companyId, List<Long> supplierIds) {
        if (jdbcTemplate == null || tenantId == null || companyId == null || supplierIds == null || supplierIds.isEmpty()) {
            return Map.of();
        }
        LocalDate over180Cutoff = LocalDate.now(NEPAL_ZONE).minusDays(180);
        String placeholders = String.join(", ", Collections.nCopies(supplierIds.size(), "?"));
        String sql = "SELECT pi.supplier_id, "
                + "COALESCE(SUM(pi.balance_amount), 0) AS over_180_balance, "
                + "COUNT(*) AS over_180_bill_count "
                + "FROM purchase_invoices pi "
                + "WHERE pi.tenant_id = ? "
                + "AND pi.company_id = ? "
                + "AND pi.status NOT IN ('CANCELLED', 'PAID') "
                + "AND pi.balance_amount > 0 "
                + "AND COALESCE(pi.due_date, pi.invoice_date) < ? "
                + "AND pi.supplier_id IN (" + placeholders + ") "
                + "GROUP BY pi.supplier_id";

        List<Object> params = new ArrayList<>(3 + supplierIds.size());
        params.add(tenantId);
        params.add(companyId);
        params.add(Date.valueOf(over180Cutoff));
        params.addAll(supplierIds);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, params.toArray());
        Map<Long, Over180Stats> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Object sidObj = row.get("supplier_id");
            if (!(sidObj instanceof Number sidNum)) {
                continue;
            }
            Long sid = sidNum.longValue();
            BigDecimal balance = toBigDecimal(row.get("over_180_balance"));
            long count = row.get("over_180_bill_count") instanceof Number n ? n.longValue() : 0L;
            result.put(sid, new Over180Stats(balance, count));
        }
        return result;
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        if (val instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return new BigDecimal(val.toString());
    }

    private record Over180Stats(BigDecimal balance, long billCount) {
        private static final Over180Stats ZERO = new Over180Stats(BigDecimal.ZERO, 0L);
    }

    private String normalizeCode(String code) {
        return code == null ? null : code.trim().toUpperCase();
    }

    private LocalDateTime toLocalDateTime(Instant instant) {
        return instant != null ? LocalDateTime.ofInstant(instant, ZoneId.systemDefault()) : null;
    }
}
