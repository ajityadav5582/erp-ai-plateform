package com.erp.business.finance.service;

/**
 * Supported industry and tax-scheme Chart of Accounts templates for Nepal businesses.
 */
public enum CoaTemplateType {
    NEPAL_PAN_RESTAURANT("Nepal PAN - Restaurant, Cafe & Bar", "नेपाल प्यान - भोजनालय तथा क्याफे", false),
    NEPAL_VAT_RESTAURANT("Nepal VAT - Restaurant, Cafe & Bar", "नेपाल भ्याट - भोजनालय तथा क्याफे", true),
    NEPAL_PAN_RETAIL("Nepal PAN - Retail & Trading", "नेपाल प्यान - खुद्रा तथा थोक व्यापार", false),
    NEPAL_VAT_RETAIL("Nepal VAT - Retail & Trading", "नेपाल भ्याट - खुद्रा तथा थोक व्यापार", true),
    NEPAL_PAN_SERVICES("Nepal PAN - Services & IT", "नेपाल प्यान - सेवा तथा परामर्श", false),
    NEPAL_VAT_SERVICES("Nepal VAT - Services & IT", "नेपाल भ्याट - सेवा तथा परामर्श", true);

    private final String description;
    private final String descriptionNepali;
    private final boolean vatApplicable;

    CoaTemplateType(String description, String descriptionNepali, boolean vatApplicable) {
        this.description = description;
        this.descriptionNepali = descriptionNepali;
        this.vatApplicable = vatApplicable;
    }

    public String getDescription() {
        return description;
    }

    public String getDescriptionNepali() {
        return descriptionNepali;
    }

    public boolean isVatApplicable() {
        return vatApplicable;
    }
}

