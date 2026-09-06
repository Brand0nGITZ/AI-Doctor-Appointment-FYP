package com.careLink.backend.dto;

import java.math.BigDecimal;
import java.util.List;

public record TreatmentCatalogResponse(List<String> doctors, List<PatientOption> patients,
                                       List<MedicationOption> medications) {
    public record PatientOption(String reference, String name, String details, String allergies,
                                String doctorName, String appointmentTime, String bookingSource) {}
    public record MedicationOption(String code, String name, String unit, BigDecimal unitPrice, List<String> dosages) {}
}
