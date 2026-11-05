package com.careLink.backend.service;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares a laboratory value with its printed reference range. The result only describes the
 * position relative to the range: it is not a clinical interpretation.
 */
final class LabResultFlag {
    private static final String NUMBER = "\\d[\\d,]*(?:\\.\\d+)?";
    private static final Pattern RANGE = Pattern.compile(
            "^\\s*[<>]?\\s*(" + NUMBER + ")\\s*[-–—]\\s*[<>]?\\s*(" + NUMBER + ")\\s*$");
    private static final Pattern BOUND = Pattern.compile("^\\s*([<>≤≥])\\s*(" + NUMBER + ")\\s*$");

    private LabResultFlag() {}

    /** Returns NORMAL, HIGH or LOW, or null when the value or range cannot be compared numerically. */
    static String evaluate(String value, String referenceRange) {
        if (value == null || referenceRange == null) return null;
        try {
            BigDecimal actual = decimal(value.replaceAll("[<>≤≥\\s*]", ""));
            Matcher range = RANGE.matcher(referenceRange);
            if (range.matches()) {
                BigDecimal low = decimal(range.group(1));
                BigDecimal high = decimal(range.group(2));
                return actual.compareTo(low) < 0 ? "LOW" : actual.compareTo(high) > 0 ? "HIGH" : "NORMAL";
            }
            Matcher bound = BOUND.matcher(referenceRange);
            if (!bound.matches()) return null;
            int comparison = actual.compareTo(decimal(bound.group(2)));
            return switch (bound.group(1)) {
                case "<" -> comparison < 0 ? "NORMAL" : "HIGH";
                case "≤" -> comparison <= 0 ? "NORMAL" : "HIGH";
                case ">" -> comparison > 0 ? "NORMAL" : "LOW";
                default -> comparison >= 0 ? "NORMAL" : "LOW";
            };
        } catch (NumberFormatException notNumeric) {
            return null;
        }
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value.replace(",", ""));
    }
}
