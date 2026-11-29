package com.erp.platform.shared.util;

/**
 * Shared formatter for fiscal-year codes used in IRD-style document numbers.
 * Converts a stored code such as {@code 2081/82} into the 2-digit form
 * {@code 081/82} expected on printed invoices.
 */
public final class FiscalYearCodeFormatter {

    private FiscalYearCodeFormatter() {
    }

    public static String format(String code) {
        if (code == null) return "081/82";
        String cleaned = code.trim();
        if (cleaned.contains("/")) {
            String[] parts = cleaned.split("/");
            if (parts.length == 2) {
                String p1 = parts[0].replaceAll("[^0-9]", "");
                String p2 = parts[1].replaceAll("[^0-9]", "");
                if (p1.length() >= 2 && p2.length() >= 2) {
                    String y1 = p1.length() == 4 ? p1.substring(1) : (p1.length() == 2 ? "0" + p1 : p1);
                    return y1 + "/" + (p2.length() > 2 ? p2.substring(p2.length() - 2) : p2);
                }
            }
        }
        return cleaned;
    }
}
