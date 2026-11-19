package com.careLink.backend.auth;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Period;

/** Patient name, phone and IC rules. The app applies the same ones in patient_input_rules.dart. */
final class PatientInputRules {
    static final String NAME = "^(?=(?:.*[A-Za-z]){2})[A-Za-z '\\-./@]+$";
    static final String NAME_MESSAGE = "Use at least 2 English letters. Spaces and ' - . / @ are also allowed.";
    /** A Malaysian mobile (01x) or landline (03 to 09), with optional spaces or dashes. */
    static final String PHONE = "^(?:\\+?60|0)[ -]?(?:1(?:[ -]?\\d){8,9}|[3-9](?:[ -]?\\d){7,8})$";
    static final String PHONE_MESSAGE = "Enter a valid Malaysian mobile or landline number.";

    private PatientInputRules() {}

    static String tidyName(String name) {
        return name.trim().replaceAll(" +", " ");
    }

    static final int MINIMUM_AGE = 13;
    static final String MINIMUM_AGE_MESSAGE = "You must be 13 or older to sign up for CareLink.";

    /**
     * The birth date in a YYMMDD-SS-NNNN IC, or null if it is not a real date. The IC gives only two digits of the
     * year, so a year after this year's two digits is the 1900s (27 is 1927) and the rest the 2000s (07 is 2007).
     */
    static LocalDate birthDate(String ic, LocalDate today) {
        int year = Integer.parseInt(ic.substring(0, 2));
        try {
            return LocalDate.of((year > today.getYear() % 100 ? 1900 : 2000) + year,
                    Integer.parseInt(ic.substring(2, 4)), Integer.parseInt(ic.substring(4, 6)));
        } catch (DateTimeException exception) {
            return null;
        }
    }

    static boolean oldEnough(LocalDate born, LocalDate today) {
        return Period.between(born, today).getYears() >= MINIMUM_AGE;
    }
}
