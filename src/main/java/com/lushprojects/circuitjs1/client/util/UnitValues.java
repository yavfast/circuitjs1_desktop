package com.lushprojects.circuitjs1.client.util;

/**
 * [SP_AGA_03_03] Strict parsing of a number written with an optional SI prefix and an optional
 * unit suffix ({@code "4.7k"}, {@code "10 uF"}, {@code "2.1 V"}, {@code "1e-16 A"}). Anything that
 * is not exactly of that form is rejected (null) — unlike the lenient JSON {@code UnitParser},
 * whose "0 on failure" result must never be taken as a value.
 * <p>
 * The value is computed from the decimal text ({@code <mantissa>e<exponent + prefix>}), so it is
 * the correctly rounded double of what was written and agrees with the lossless JSON unit text
 * ({@code getJsonUnitText}, RULE_STYLE_010). Stateless (L0): used by the agent property values
 * and by the model codec ({@code io/ModelSpecCodec}).
 */
public final class UnitValues {

    private static final String[] PREFIXES = { "f", "p", "n", "u", "μ", "m", "k", "K", "M", "G", "T" };
    private static final int[] PREFIX_EXP = { -15, -12, -9, -6, -6, -3, 3, 3, 6, 9, 12 };

    private UnitValues() {
    }

    /**
     * Parses {@code <number>[ ][prefix][unit]} fully; {@code unit} may be null (no unit allowed,
     * a prefix alone still is). Matching of the unit is case-sensitive, except that {@code Ohm}
     * and {@code Ω} are both accepted for resistance.
     *
     * @return the finite value, or null when the text is not of that form
     */
    public static Double parse(String text, String unit) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        int i = 0;
        int n = s.length();
        if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
            i++;
        }
        int digits = 0;
        while (i < n && Character.isDigit(s.charAt(i))) {
            i++;
            digits++;
        }
        if (i < n && s.charAt(i) == '.') {
            i++;
            while (i < n && Character.isDigit(s.charAt(i))) {
                i++;
                digits++;
            }
        }
        if (digits == 0) {
            return null;
        }
        String mantissa = s.substring(0, i);
        int exp = 0;
        // an exponent needs digits after 'e' ("5e3"); "5 e" is not one
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (s.charAt(j) == '+' || s.charAt(j) == '-')) {
                j++;
            }
            int k = j;
            while (k < n && Character.isDigit(s.charAt(k))) {
                k++;
            }
            if (k > j) {
                try {
                    exp = Integer.parseInt(s.substring(i + 1, k).replace("+", ""));
                } catch (NumberFormatException e) {
                    return null;
                }
                i = k;
            }
        }
        String rest = s.substring(i).trim();
        int prefixExp;
        if (rest.isEmpty() || matchesUnit(rest, unit)) {
            prefixExp = 0;
        } else {
            prefixExp = Integer.MIN_VALUE;
            for (int p = 0; p < PREFIXES.length; p++) {
                String pre = PREFIXES[p];
                if (rest.startsWith(pre)) {
                    String tail = rest.substring(pre.length());
                    if (tail.isEmpty() || matchesUnit(tail, unit)) {
                        prefixExp = PREFIX_EXP[p];
                        break;
                    }
                }
            }
            if (prefixExp == Integer.MIN_VALUE) {
                return null;
            }
        }
        double d;
        try {
            // decimal exponent arithmetic keeps the result correctly rounded ("4.7k" = 4700)
            d = Double.parseDouble(mantissa + "e" + (exp + prefixExp));
        } catch (NumberFormatException e) {
            return null;
        }
        return Double.isNaN(d) || Double.isInfinite(d) ? null : d;
    }

    /**
     * [SP_EIC_02_04] The number a person typed into a dialog: {@link #parse} and the habits of
     * writing it - {@code 2k2}, {@code 1meg}, a prefix or the unit in the other case ({@code 10UF},
     * {@code 5 ohms}), a decimal comma ({@code 3,3k}). A comma before each group of three digits
     * separates thousands.
     *
     * @return the finite value, or null when the text cannot be read as one number
     */
    public static Double parseTyped(String text, String unit) {
        String s = text.trim().replace('\u00b5', 'u');
        if (s.matches("[-+]?[1-9][0-9]{0,2}(,[0-9]{3})+([^0-9,].*)?")) {
            s = s.replace(",", "");
        } else if (s.indexOf('.') < 0 && s.indexOf(',') == s.lastIndexOf(',')) {
            s = s.replace(',', '.');
        }
        s = s.replaceAll("^([-+]?[0-9]+)([pPnNuUmMkKgG])([0-9]+)([^0-9]*)$", "$1.$3$2$4");
        s = s.replaceAll("[mM][eE][gG]", "M");
        Double value = parse(s, unit);
        if (value != null) {
            return value;
        }
        String number = withoutUnit(s, unit);
        if (number == null) {
            return parseAnyCase(s);
        }
        // "1mhz" is meant as megahertz: not to be read as the thousandth of a hertz
        return "Hz".equals(unit) && number.endsWith("m") ? null : parseAnyCase(number);
    }

    /** The text without the unit at its end in whatever case, or null when there is none. */
    private static String withoutUnit(String s, String unit) {
        String lower = s.toLowerCase();
        for (String u : "Ohm".equals(unit) ? new String[] { "ohms", "ohm", "\u03c9" } : unit == null ? new String[0] : new String[] { unit.toLowerCase() }) {
            if (lower.endsWith(u)) {
                return s.substring(0, s.length() - u.length()).trim();
            }
        }
        return null;
    }

    /** Reads a number without a unit; the prefixes with one meaning may be in the other case. */
    private static Double parseAnyCase(String s) {
        Double value = parse(s, null);
        if (value == null && !s.isEmpty()) {
            int last = s.length() - 1;
            char c = s.charAt(last);
            if ("PNUF".indexOf(c) >= 0) {
                value = parse(s.substring(0, last) + Character.toLowerCase(c), null);
            } else if (c == 'g') {
                value = parse(s.substring(0, last) + 'G', null);
            }
        }
        return value;
    }

    private static boolean matchesUnit(String s, String unit) {
        if (unit == null) {
            return false;
        }
        if (s.equals(unit)) {
            return true;
        }
        return ("Ohm".equals(unit) && s.equals("Ω")) || ("Ω".equals(unit) && s.equals("Ohm"));
    }
}
