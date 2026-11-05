package com.careLink.backend.dto;

import java.util.List;
import java.util.UUID;

public record MedicationScheduleResponse(List<Dose> doses, List<AsNeeded> asNeeded, String nextDoseLabel,
                                         List<String> nextDoseMedicines, boolean remindersEnabled) {
    public record Dose(UUID id, String medicationName, String instruction, String doctorName, String timeLabel,
                       String status, int doseNumber, int totalDoses) {}

    public record AsNeeded(String medicationName, String dosage, String doctorName) {}
}
