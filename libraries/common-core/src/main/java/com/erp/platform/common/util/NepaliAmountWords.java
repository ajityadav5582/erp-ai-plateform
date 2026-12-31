package com.erp.platform.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * South Asian / Nepali currency-to-words converter supporting Arab, Crore, Lakh,
 * Thousand, Hundred, and Paisa formatting (matching frontend {@code amountToWords}).
 */
public final class NepaliAmountWords {

    private static final String[] ONES = {
            "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
            "Seventeen", "Eighteen", "Nineteen"
    };

    private static final String[] TENS = {
            "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    };

    private static final long ARAB = 1_000_000_000L;
    private static final long CRORE = 10_000_000L;
    private static final long LAKH = 100_000L;
    private static final long THOUSAND = 1_000L;

    private NepaliAmountWords() {
    }

    /**
     * Converts a monetary amount into South Asian English words without a currency label
     * (ideal for pre-printed cheque stationery that already displays "Rupees"),
     * e.g. {@code 125000.50 -> "One Lakh Twenty-Five Thousand and Fifty Paisa Only"}.
     */
    public static String toWords(BigDecimal amount) {
        return toWords(amount, null);
    }

    /**
     * Converts a monetary amount into South Asian English words with an optional currency label
     * (e.g. {@code "NPR"} or {@code "Rupees"}).
     */
    public static String toWords(BigDecimal amount, String currency) {
        if (amount == null) {
            return "Zero Only";
        }
        BigDecimal scaled = amount.abs().setScale(2, RoundingMode.HALF_UP);
        long integerPart = scaled.longValue();
        int paisaPart = scaled.remainder(BigDecimal.ONE)
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();

        if (integerPart == 0 && paisaPart == 0) {
            return "Zero Only";
        }

        StringBuilder words = new StringBuilder();
        long remaining = integerPart;

        if (remaining >= ARAB) {
            long arabs = remaining / ARAB;
            appendGroup(words, convertWholeNumber(arabs) + " Arab");
            remaining %= ARAB;
        }
        if (remaining >= CRORE) {
            long crores = remaining / CRORE;
            appendGroup(words, convertBelowThousand((int) crores) + " Crore");
            remaining %= CRORE;
        }
        if (remaining >= LAKH) {
            long lakhs = remaining / LAKH;
            appendGroup(words, convertBelowThousand((int) lakhs) + " Lakh");
            remaining %= LAKH;
        }
        if (remaining >= THOUSAND) {
            long thousands = remaining / THOUSAND;
            appendGroup(words, convertBelowThousand((int) thousands) + " Thousand");
            remaining %= THOUSAND;
        }
        if (remaining > 0) {
            appendGroup(words, convertBelowThousand((int) remaining));
        }

        if (words.isEmpty()) {
            words.append("Zero");
        }

        if (currency != null && !currency.isBlank()) {
            words.append(' ').append(currency.trim());
        }

        if (paisaPart > 0) {
            words.append(" and ").append(convertBelowThousand(paisaPart)).append(" Paisa");
        }

        words.append(" Only");
        return words.toString().trim();
    }

    private static String convertWholeNumber(long n) {
        if (n >= THOUSAND) {
            StringBuilder sb = new StringBuilder();
            if (n >= CRORE) {
                appendGroup(sb, convertBelowThousand((int) (n / CRORE)) + " Crore");
                n %= CRORE;
            }
            if (n >= LAKH) {
                appendGroup(sb, convertBelowThousand((int) (n / LAKH)) + " Lakh");
                n %= LAKH;
            }
            if (n >= THOUSAND) {
                appendGroup(sb, convertBelowThousand((int) (n / THOUSAND)) + " Thousand");
                n %= THOUSAND;
            }
            if (n > 0) {
                appendGroup(sb, convertBelowThousand((int) n));
            }
            return sb.toString();
        }
        return convertBelowThousand((int) n);
    }

    private static String convertBelowThousand(int n) {
        if (n <= 0) {
            return "";
        }
        if (n < 20) {
            return ONES[n];
        }
        if (n < 100) {
            int tens = n / 10;
            int rem = n % 10;
            return rem == 0 ? TENS[tens] : TENS[tens] + "-" + ONES[rem];
        }
        int hundreds = n / 100;
        int rem = n % 100;
        return rem == 0
                ? ONES[hundreds] + " Hundred"
                : ONES[hundreds] + " Hundred " + convertBelowThousand(rem);
    }

    private static void appendGroup(StringBuilder sb, String part) {
        if (part == null || part.isBlank()) {
            return;
        }
        if (!sb.isEmpty()) {
            sb.append(' ');
        }
        sb.append(part.trim());
    }
}
