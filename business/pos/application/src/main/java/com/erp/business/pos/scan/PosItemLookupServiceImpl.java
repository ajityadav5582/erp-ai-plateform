package com.erp.business.pos.scan;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.pos.pricing.PosPricingService;
import com.erp.business.pos.pricing.ResolvedPrice;
import com.erp.business.pos.scan.dto.ScannedItemResponse;
import com.erp.business.pos.scan.exception.ItemNotScannableException;
import com.erp.business.pos.shared.security.PosScanPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves a scanned code to a priced item in a single catalogue lookup, then
 * attaches the resolved price and VAT so the terminal can add the line and show
 * totals without a second round-trip.
 */
@Service
@Transactional(readOnly = true)
public class PosItemLookupServiceImpl implements PosItemLookupService {

    private final BarcodeResolver barcodeResolver;
    private final PosPricingService pricingService;
    private final CompanyRepository companyRepository;
    private final BusinessContextAccessor context;

    public PosItemLookupServiceImpl(BarcodeResolver barcodeResolver, PosPricingService pricingService) {
        this(barcodeResolver, pricingService, null, null);
    }

    @Autowired
    public PosItemLookupServiceImpl(BarcodeResolver barcodeResolver, PosPricingService pricingService,
                                    @Autowired(required = false) CompanyRepository companyRepository,
                                    @Autowired(required = false) BusinessContextAccessor context) {
        this.barcodeResolver = barcodeResolver;
        this.pricingService = pricingService;
        this.companyRepository = companyRepository;
        this.context = context;
    }

    @Override
    @RequiresPermission(PosScanPermissions.POS_SCAN)
    public ScannedItemResponse resolve(String code) {
        ItemService.ItemResponse item = barcodeResolver.resolve(code)
                .orElseThrow(() -> new ItemNotScannableException(
                        "No item found for code '" + code + "'"));

        Long companyId = (context != null) ? context.getCompanyId() : null;
        boolean vatApplicable = (companyId != null && companyRepository != null) && companyRepository.findById(companyId)
                .map(c -> c.getTaxScheme().isVatApplicable())
                .orElse(false);

        ResolvedPrice price = pricingService.resolvePrice(item, vatApplicable);
        boolean hasExciseDuty = (item.getExciseType() != null
                && !item.getExciseType().isBlank()
                && !"NONE".equalsIgnoreCase(item.getExciseType().trim()))
                || (item.getExciseRate() != null && item.getExciseRate().signum() > 0)
                || (item.getExciseAmount() != null && item.getExciseAmount().signum() > 0);

        return new ScannedItemResponse(
                item.getId(),
                item.getSku(),
                item.getBarcode(),
                item.getName(),
                item.getUnitCode(),
                price.unitPrice(),
                price.vatType(),
                price.vatRate(),
                item.getAvailableStock(),
                item.getIsStockable(),
                hasExciseDuty
        );
    }
}
