package com.careLink.backend.dto;

import com.careLink.backend.entity.Invoice;
import com.careLink.backend.entity.Treatment;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record InvoiceResponse(UUID id, String invoiceNumber, String clinicName, String patientName, String doctorName,
                              LocalDate visitDate, String diagnosis, List<LineItem> lineItems,
                              BigDecimal consultationFee, BigDecimal medicationSubtotal, BigDecimal totalAmount,
                              String currency, String status, String paymentMethod, Instant paidAt, String paidByName,
                              Instant createdAt, boolean medicalReportReady,
                              Instant medicalReportRequestedAt, Instant medicalReportDueAt,
                              boolean treatingDoctorActive, String clinicPhone) {

    public record LineItem(String description, String detail, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}

    public static InvoiceResponse from(Invoice invoice) {
        Treatment treatment = invoice.getTreatment();
        List<LineItem> lines = new ArrayList<>();
        lines.add(new LineItem("Consultation fee", treatment.getDoctorName(), 1,
                invoice.getConsultationFee(), invoice.getConsultationFee()));
        treatment.getPrescriptions().forEach(item -> lines.add(new LineItem(item.getMedicationName(), item.getDosage(),
                item.getQuantity(), item.getUnitPrice(), item.getLineTotal())));
        return new InvoiceResponse(invoice.getId(), invoice.getInvoiceNumber(), invoice.getClinic().getName(),
                treatment.getPatientName(), treatment.getDoctorName(), treatment.getVisitDate(), treatment.getDiagnosis(),
                lines, invoice.getConsultationFee(), invoice.getMedicationSubtotal(), invoice.getTotalAmount(),
                invoice.getCurrency(), invoice.getStatus(), invoice.getPaymentMethod(), invoice.getPaidAt(),
                invoice.getPaidBy() == null ? null : invoice.getPaidBy().getFullName(), invoice.getCreatedAt(),
                treatment.getMedicalReport() != null, treatment.getMedicalReportRequestedAt(),
                treatment.getMedicalReportDueAt(), treatingDoctorActive(treatment), invoice.getClinic().getPhone());
    }

    /** A request to a doctor who has left the clinic would reach nobody, so the app asks the patient to call instead. */
    public static boolean treatingDoctorActive(Treatment treatment) {
        return treatment.getDoctorStaff() != null && treatment.getDoctorStaff().getUser().isActive();
    }
}
