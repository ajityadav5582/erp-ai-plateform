package com.erp.business.inventory.taxrate;

import com.erp.business.inventory.domain.TaxRate;
import com.erp.business.inventory.domain.TaxabilityType;
import com.erp.business.inventory.infrastructure.persistence.TaxRateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class TaxRateServiceImpl implements TaxRateService {

    private final TaxRateRepository repository;

    public TaxRateServiceImpl(TaxRateRepository repository) {
        this.repository = repository;
    }

    @Override
    public TaxRate create(Long tenantId, Long companyId, String code, String name, BigDecimal rate,
                         TaxabilityType applicability, LocalDate effectiveFrom, LocalDate effectiveTo) {
        TaxRate tr = TaxRate.builder()
                .code(code)
                .name(name)
                .rate(rate)
                .applicability(applicability)
                .effectiveFrom(effectiveFrom)
                .effectiveTo(effectiveTo)
                .isActive(Boolean.TRUE)
                .build();
        tr.assignScope(tenantId, companyId);
        return repository.save(tr);
    }

    @Override
    @Transactional
    public List<TaxRate> list(Long tenantId, Long companyId) {
        List<TaxRate> list = repository.findByTenantIdAndCompanyId(tenantId, companyId);
        if (list.isEmpty()) {
            seedDefaultTaxRates(tenantId, companyId);
            list = repository.findByTenantIdAndCompanyId(tenantId, companyId);
        }
        return list;
    }

    @Override
    @Transactional
    public Optional<TaxRate> findActive(Long tenantId, Long companyId, String code, LocalDate asOf) {
        LocalDate date = asOf != null ? asOf : LocalDate.now();
        String searchCode = (code != null && !code.isBlank()) ? code.trim() : "VAT";

        Optional<TaxRate> rate = repository.findFirstByTenantIdAndCompanyIdAndCodeIgnoreCaseAndIsActiveTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                tenantId, companyId, searchCode, date);

        if (rate.isEmpty()) {
            if ("VAT".equalsIgnoreCase(searchCode)) {
                rate = repository.findFirstByTenantIdAndCompanyIdAndCodeIgnoreCaseAndIsActiveTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                        tenantId, companyId, "VAT13", date);
            } else if ("VAT13".equalsIgnoreCase(searchCode)) {
                rate = repository.findFirstByTenantIdAndCompanyIdAndCodeIgnoreCaseAndIsActiveTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                        tenantId, companyId, "VAT", date);
            }
        }

        if (rate.isEmpty()) {
            seedDefaultTaxRates(tenantId, companyId);
            rate = repository.findFirstByTenantIdAndCompanyIdAndCodeIgnoreCaseAndIsActiveTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                    tenantId, companyId, searchCode, date);
            if (rate.isEmpty() && "VAT".equalsIgnoreCase(searchCode)) {
                rate = repository.findFirstByTenantIdAndCompanyIdAndCodeIgnoreCaseAndIsActiveTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                        tenantId, companyId, "VAT13", date);
            }
        }
        return rate;
    }

    @Override
    public void seedDefaultTaxRates(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            return;
        }
        try {
            List<TaxRate> existing = repository.findByTenantIdAndCompanyId(tenantId, companyId);
            boolean hasVat = existing.stream().anyMatch(tr -> "VAT".equalsIgnoreCase(tr.getCode()) || "VAT13".equalsIgnoreCase(tr.getCode()));
            boolean hasZero = existing.stream().anyMatch(tr -> "VAT0".equalsIgnoreCase(tr.getCode()) || "EXEMPT".equalsIgnoreCase(tr.getCode()));

            if (!hasVat) {
                create(tenantId, companyId, "VAT", "Value Added Tax (13%)", new BigDecimal("13.00"),
                        TaxabilityType.TAXABLE, LocalDate.of(2020, 1, 1), null);
                create(tenantId, companyId, "VAT13", "VAT 13%", new BigDecimal("13.00"),
                        TaxabilityType.TAXABLE, LocalDate.of(2020, 1, 1), null);
            }
            if (!hasZero) {
                create(tenantId, companyId, "VAT0", "VAT Exempt 0%", BigDecimal.ZERO,
                        TaxabilityType.EXEMPT, LocalDate.of(2020, 1, 1), null);
                create(tenantId, companyId, "EXEMPT", "Exempt 0%", BigDecimal.ZERO,
                        TaxabilityType.EXEMPT, LocalDate.of(2020, 1, 1), null);
            }
        } catch (Exception ignored) {
        }
    }
}
