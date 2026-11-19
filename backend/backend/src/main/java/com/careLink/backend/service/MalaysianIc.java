package com.careLink.backend.service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;

/**
 * What a Malaysian MyKad number (YYMMDD-PB-###G) says about its holder: the first six digits are the date of birth,
 * and the last digit is odd for men and even for women.
 */
public final class MalaysianIc {
    private MalaysianIc() {}

    /** The date of birth, or empty when the first six digits are not a real date on or before today. */
    public static Optional<LocalDate> dateOfBirth(String icNumber, LocalDate today) {
        String digits = digits(icNumber);
        if (digits.length() != 12) return Optional.empty();
        int year = Integer.parseInt(digits.substring(0, 2));
        int month = Integer.parseInt(digits.substring(2, 4));
        int day = Integer.parseInt(digits.substring(4, 6));
        // "90" is 1990 and "15" is 2015: a two-digit year later than this year's belongs to the last century.
        int century = year > today.getYear() % 100 ? 1900 : 2000;
        try {
            LocalDate born = LocalDate.of(century + year, month, day);
            return born.isAfter(today) ? Optional.empty() : Optional.of(born);
        } catch (DateTimeException exception) {
            return Optional.empty();
        }
    }

    /** MALE when the last digit is odd, FEMALE when it is even; empty when the number is incomplete. */
    public static Optional<String> gender(String icNumber) {
        String digits = digits(icNumber);
        if (digits.length() != 12) return Optional.empty();
        return Optional.of((digits.charAt(11) - '0') % 2 == 1 ? "MALE" : "FEMALE");
    }

    private static String digits(String icNumber) {
        return icNumber == null ? "" : icNumber.replaceAll("\\D", "");
    }
}
