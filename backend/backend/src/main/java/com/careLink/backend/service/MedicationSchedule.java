package com.careLink.backend.service;

import com.careLink.backend.entity.TreatmentPrescription;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the doctor's dosage phrase into fixed dose times. Phrases without a set time, such as
 * "when required", return no times: the patient takes those when needed and gets no reminder.
 */
final class MedicationSchedule {
    private static final Pattern AMOUNT = Pattern.compile("^(\\d+)\\s*(mL)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern FREQUENCY = Pattern.compile("\\s*(once daily|twice daily|three times daily|at night)");
    /** The clinic sells syrup in 5 mL units, so a 10 mL dose uses 2 of the prescribed quantity. */
    private static final int SYRUP_UNIT_ML = 5;

    private MedicationSchedule() {}

    static List<LocalTime> timesFor(String dosage) {
        if (dosage.contains("three times daily")) return List.of(LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(20, 0));
        if (dosage.contains("twice daily")) return List.of(LocalTime.of(8, 0), LocalTime.of(20, 0));
        if (dosage.contains("once daily")) return List.of(LocalTime.of(8, 0));
        if (dosage.contains("at night")) return List.of(LocalTime.of(21, 0));
        return List.of();
    }

    /** The dose with its timing removed: "1 capsule twice daily before food" becomes "1 capsule before food". */
    static String instruction(String dosage) {
        return FREQUENCY.matcher(dosage).replaceAll("").trim();
    }

    /** How much of the prescribed quantity one dose uses. */
    static int unitsPerDose(String dosage) {
        Matcher match = AMOUNT.matcher(dosage);
        if (!match.find()) return 1;
        int amount = Integer.parseInt(match.group(1));
        return match.group(2) == null ? amount : Math.max(1, amount / SYRUP_UNIT_ML);
    }

    /** The course ends when the medicine runs out. Leftovers too small for a full dose are not counted. */
    static int totalDoses(String dosage, int quantity) {
        return Math.max(1, quantity / unitsPerDose(dosage));
    }

    /** The times the doctor typed for this medicine, otherwise the usual times for its dosage. */
    static List<LocalTime> timesFor(TreatmentPrescription prescription) {
        List<LocalTime> typed = prescription.getReminderTimes();
        return typed.isEmpty() ? timesFor(prescription.getDosage()) : typed;
    }

    /** Every dose time, starting from the first of the day's times after the invoice was paid. */
    static List<Instant> dueTimes(List<LocalTime> times, String dosage, int quantity, Instant paidAt, ZoneId zone) {
        if (times.isEmpty()) return List.of();
        int total = totalDoses(dosage, quantity);
        List<Instant> due = new ArrayList<>(total);
        for (LocalDate day = LocalDate.ofInstant(paidAt, zone); due.size() < total; day = day.plusDays(1)) {
            for (LocalTime time : times) {
                Instant at = day.atTime(time).atZone(zone).toInstant();
                if (at.isAfter(paidAt) && due.size() < total) due.add(at);
            }
        }
        return due;
    }
}
