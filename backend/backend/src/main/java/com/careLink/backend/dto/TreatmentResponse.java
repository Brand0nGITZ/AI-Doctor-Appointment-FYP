package com.careLink.backend.dto;

import com.careLink.backend.entity.Treatment;
import com.careLink.backend.entity.TreatmentMedicalReport;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TreatmentResponse(UUID id, UUID appointmentId, String patientReference, String patientName, String doctorName,
                                LocalDate visitDate, String diagnosis, String clinicalNotes,
                                BigDecimal consultationFee, BigDecimal medicationSubtotal,
                                BigDecimal totalAmount, String status, List<PrescriptionResponse> prescriptions,
                                MedicalReport medicalReport, Instant medicalReportRequestedAt, Instant medicalReportDueAt) {
    /** Null until the doctor writes the visit's medical report. */
    public record MedicalReport(String symptoms, String diagnosis, String treatmentReasons, Instant updatedAt) {
        static MedicalReport from(TreatmentMedicalReport report) {
            return report == null ? null : new MedicalReport(report.getSymptoms(), report.getDiagnosis(),
                    report.getTreatmentReasons(), report.getUpdatedAt());
        }
    }

    public static TreatmentResponse from(Treatment treatment) {
        return new TreatmentResponse(treatment.getId(), treatment.getAppointment() == null ? null : treatment.getAppointment().getId(),
                treatment.getPatientReference(), treatment.getPatientName(),
                treatment.getDoctorName(), treatment.getVisitDate(), treatment.getDiagnosis(), treatment.getClinicalNotes(),
                treatment.getConsultationFee(), treatment.getMedicationSubtotal(), treatment.getTotalAmount(),
                treatment.getStatus(), treatment.getPrescriptions().stream().map(PrescriptionResponse::from).toList(),
                MedicalReport.from(treatment.getMedicalReport()), treatment.getMedicalReportRequestedAt(),
                treatment.getMedicalReportDueAt());
    }
}
