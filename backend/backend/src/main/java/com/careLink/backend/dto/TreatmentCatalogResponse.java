package com.careLink.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TreatmentCatalogResponse(List<String> doctors, List<PatientOption> patients,
                                       List<MedicationOption> medications) {
    public record PatientOption(java.util.UUID appointmentId, String reference, String name, String phone,
                                String details, String allergies, String doctorName, LocalDate appointmentDate,
                                String appointmentTime, String bookingSource, String visitReason, int queueNumber) {}
    public record MedicationOption(String code, String name, String unit, BigDecimal unitPrice, List<String> dosages) {}
}
