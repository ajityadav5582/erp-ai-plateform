package com.erp.business.inventory.interfaces.adapter;

import com.erp.business.inventory.interfaces.tax.TaxRateService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

@Component
public class TaxRateServiceAdapter implements TaxRateService {

    private final com.erp.business.inventory.taxrate.TaxRateService internalTaxRateService;

    public TaxRateServiceAdapter(com.erp.business.inventory.taxrate.TaxRateService internalTaxRateService) {
        this.internalTaxRateService = internalTaxRateService;
    }

    @Override
    public TaxRateService.TaxRate findActive(Long tenantId, Long companyId, String code, LocalDate asOf) {
        LocalDate date = asOf != null ? asOf : LocalDate.now();
        String searchCode = (code != null && !code.isBlank()) ? code.trim() : "VAT";

        Optional<com.erp.business.inventory.domain.TaxRate> rateOpt =
                internalTaxRateService.findActive(tenantId, companyId, searchCode, date);

        if (rateOpt.isPresent()) {
            com.erp.business.inventory.domain.TaxRate tr = rateOpt.get();
            return new TaxRateService.TaxRate(
                    tr.getId(), tr.getCode(), tr.getName(), tr.getRate(),
                    tr.getApplicability() != null ? tr.getApplicability().name() : "TAXABLE",
                    tr.getEffectiveFrom(), tr.getEffectiveTo());
        }

        // Safety fallback: Nepal statutory 13% standard VAT under Nepal VAT Act 2052
        if ("VAT".equalsIgnoreCase(searchCode) || "VAT13".equalsIgnoreCase(searchCode) || "STANDARD".equalsIgnoreCase(searchCode)) {
            return new TaxRateService.TaxRate(
                    1L, "VAT", "Value Added Tax (13%)", new BigDecimal("13.00"),
                    "TAXABLE", LocalDate.of(2020, 1, 1), null);
        }

        return null;
    }
}
