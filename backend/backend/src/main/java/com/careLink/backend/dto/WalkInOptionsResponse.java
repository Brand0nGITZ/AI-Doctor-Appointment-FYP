package com.careLink.backend.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Who can see a walk-in now. {@code open} is false when the clinic is closed for the rest of today, with the reason
 * in {@code message}. {@code recommendedDoctor} is the doctor who can see the patient soonest.
 */
public record WalkInOptionsResponse(LocalDate date, LocalTime now, boolean open, String message, int durationMinutes,
                                    String recommendedDoctor, List<DoctorOption> doctors) {
    /** {@code estimatedStart} is null when the doctor cannot fit the walk-in in before closing. */
    public record DoctorOption(String doctorName, boolean available, boolean inConsultation, int patientsAhead,
                               LocalTime estimatedStart, LocalTime estimatedEnd) {}

    /** A returning patient found by IC number at this clinic. */
    public record KnownPatient(boolean found, String fullName, String phone, String gender) {}
}
