package com.careLink.backend.dto;

import com.careLink.backend.entity.Treatment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TreatmentResponse(UUID id, UUID appointmentId, String patientReference, String patientName, String doctorName,
                                LocalDate visitDate, String diagnosis, String clinicalNotes,
                                BigDecimal consultationFee, BigDecimal medicationSubtotal,
                                BigDecimal totalAmount, String status, List<PrescriptionResponse> prescriptions) {
    public static TreatmentResponse from(Treatment treatment) {
        return new TreatmentResponse(treatment.getId(), treatment.getAppointment() == null ? null : treatment.getAppointment().getId(),
                treatment.getPatientReference(), treatment.getPatientName(),
                treatment.getDoctorName(), treatment.getVisitDate(), treatment.getDiagnosis(), treatment.getClinicalNotes(),
                treatment.getConsultationFee(), treatment.getMedicationSubtotal(), treatment.getTotalAmount(),
                treatment.getStatus(), treatment.getPrescriptions().stream().map(PrescriptionResponse::from).toList());
    }
}
