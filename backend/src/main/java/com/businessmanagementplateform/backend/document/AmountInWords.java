package com.businessmanagementplateform.backend.document;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Writes an amount in French words, as printed at the bottom of a Tunisian invoice:
 * 1230.500 gives "Mille deux cent trente dinars et cinq cents millimes".
 * Spelling of the traditional rules: "vingt et un", "quatre-vingts", "deux cents", "mille" invariable.
 */
public final class AmountInWords {

    private static final String[] UNITS = {
            "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"};

    private static final String[] TENS = {
            "", "", "vingt", "trente", "quarante", "cinquante", "soixante"};

    private static final long MAX = 999_999_999_999L;

    private AmountInWords() {
    }

    /** The amount in dinars and millimes, starting with a capital letter. */
    public static String dinars(BigDecimal amount) {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("A negative amount cannot be written in words: " + amount);
        }
        BigDecimal rounded = amount.setScale(3, RoundingMode.HALF_UP);
        long dinars = rounded.longValue();
        int millimes = rounded.remainder(BigDecimal.ONE).movePointRight(3).intValue();

        String text;
        if (dinars == 0 && millimes > 0) {
            text = millimes(millimes);
        } else {
            text = number(dinars) + dinarUnit(dinars);
            if (millimes > 0) {
                text += " et " + millimes(millimes);
            }
        }
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** A whole number in words, up to 999 999 999 999. */
    public static String number(long n) {
        if (n < 0 || n > MAX) {
            throw new IllegalArgumentException("Out of range: " + n);
        }
        if (n == 0) {
            return UNITS[0];
        }
        int billions = (int) (n / 1_000_000_000L);
        int millions = (int) (n / 1_000_000L % 1000);
        int thousands = (int) (n / 1000 % 1000);
        int rest = (int) (n % 1000);

        StringBuilder words = new StringBuilder();
        // "milliard" and "million" are nouns: "deux cents millions" takes the plural.
        appendScale(words, billions, "milliard");
        appendScale(words, millions, "million");
        if (thousands > 0) {
            // "mille" is invariable and never preceded by "un"; "cent" and "vingt" stay singular before it.
            append(words, thousands == 1 ? "mille" : belowThousand(thousands, false) + " mille");
        }
        if (rest > 0) {
            append(words, belowThousand(rest, true));
        }
        return words.toString();
    }

    private static String dinarUnit(long dinars) {
        // "un million de dinars", but "un million deux cents dinars".
        String de = dinars > 0 && dinars % 1_000_000 == 0 ? " de" : "";
        return de + (dinars > 1 ? " dinars" : " dinar");
    }

    private static String millimes(int millimes) {
        return number(millimes) + (millimes > 1 ? " millimes" : " millime");
    }

    private static void appendScale(StringBuilder words, int count, String unit) {
        if (count > 0) {
            append(words, count == 1 ? "un " + unit : belowThousand(count, true) + " " + unit + "s");
        }
    }

    private static void append(StringBuilder words, String part) {
        if (!words.isEmpty()) {
            words.append(' ');
        }
        words.append(part);
    }

    /**
     * @param last whether nothing but a noun follows (not "mille"): "deux cents" and "quatre-vingts"
     *             then take an s
     */
    private static String belowThousand(int n, boolean last) {
        int hundreds = n / 100;
        int rest = n % 100;
        if (hundreds == 0) {
            return belowHundred(rest, last);
        }
        String words = hundreds == 1 ? "cent" : UNITS[hundreds] + " cent";
        if (rest == 0) {
            return hundreds > 1 && last ? words + "s" : words;
        }
        return words + " " + belowHundred(rest, last);
    }

    private static String belowHundred(int n, boolean last) {
        if (n < 20) {
            return UNITS[n];
        }
        int tens = n / 10;
        int units = n % 10;
        if (tens == 7 || tens == 9) {
            // 70 to 79 = soixante + 10 to 19 ; 90 to 99 = quatre-vingt + 10 to 19.
            String base = tens == 7 ? "soixante" : "quatre-vingt";
            String link = tens == 7 && units == 1 ? " et " : "-";
            return base + link + UNITS[10 + units];
        }
        if (tens == 8) {
            if (units == 0) {
                return last ? "quatre-vingts" : "quatre-vingt";
            }
            return "quatre-vingt-" + UNITS[units];
        }
        if (units == 0) {
            return TENS[tens];
        }
        return TENS[tens] + (units == 1 ? " et un" : "-" + UNITS[units]);
    }
}
