package com.erp.business.pos.capability;

import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Backend mirror of {@code frontend/src/config/pos-capabilities.ts}.
 * Derives POS capability flags from the company's business type string.
 * Shared cart/checkout/tax/payment behaviour stays common; only these flags vary.
 */
@Service
public class PosCapabilityService {

    private static final Map<String, PosCapabilities> BY_TYPE = Map.ofEntries(
            Map.entry("RESTAURANT", new PosCapabilities(false, true, true, true, false, true)),
            Map.entry("CAFE", new PosCapabilities(false, true, true, true, false, true)),
            Map.entry("HOTEL", new PosCapabilities(false, true, true, true, false, true)),
            Map.entry("PETROL_PUMP", new PosCapabilities(false, true, false, false, false, false)),
            Map.entry("RETAIL", new PosCapabilities(true, true, false, true, false, false)),
            Map.entry("WHOLESALE_TRADING", new PosCapabilities(true, true, false, true, true, false)),
            Map.entry("MANUFACTURING", new PosCapabilities(true, true, false, true, true, false)),
            Map.entry("SWEETS_RETAIL", new PosCapabilities(true, true, false, true, true, false)),
            Map.entry("GENERAL_RETAIL", new PosCapabilities(true, true, false, true, false, false)),
            Map.entry("GROCERY", new PosCapabilities(true, true, false, true, true, false)),
            Map.entry("HARDWARE", new PosCapabilities(true, true, false, true, false, false)),
            Map.entry("SANITARY", new PosCapabilities(true, true, false, true, false, false)),
            Map.entry("PHARMACY", new PosCapabilities(true, true, false, true, true, false)),
            Map.entry("CLOTHING", new PosCapabilities(true, true, false, true, false, false)),
            Map.entry("SERVICES", new PosCapabilities(false, true, true, false, false, true))
    );

    private static final java.util.Set<String> HOSPITALITY_TYPES =
            java.util.Set.of("RESTAURANT", "CAFE", "HOTEL");

    public PosCapabilities getCapabilities(String businessType) {
        if (businessType == null || businessType.isBlank()) {
            return PosCapabilities.DEFAULT;
        }
        return BY_TYPE.getOrDefault(businessType.toUpperCase(), PosCapabilities.DEFAULT);
    }

    /**
     * Returns true only for hospitality business types (RESTAURANT, CAFE, HOTEL)
     * that use floor/table management and kitchen order tickets (KOT/KDS).
     * Excludes SERVICES even though SERVICES enables orderTypes and serviceSelection.
     */
    public boolean isRestaurantFamily(String businessType) {
        if (businessType == null || businessType.isBlank()) {
            return false;
        }
        return HOSPITALITY_TYPES.contains(businessType.trim().toUpperCase(java.util.Locale.ROOT));
    }
}
