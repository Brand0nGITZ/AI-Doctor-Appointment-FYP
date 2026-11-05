package com.careLink.backend.auth;

import java.time.DateTimeException;
import java.time.LocalDate;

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

    /** Expects the YYMMDD-SS-NNNN format. 2000 is a leap year, so 29 Feb 00 counts as a real date. */
    static boolean hasRealBirthDate(String ic) {
        try {
            LocalDate.of(2000 + Integer.parseInt(ic.substring(0, 2)),
                    Integer.parseInt(ic.substring(2, 4)), Integer.parseInt(ic.substring(4, 6)));
            return true;
        } catch (DateTimeException exception) {
            return false;
        }
    }
}
