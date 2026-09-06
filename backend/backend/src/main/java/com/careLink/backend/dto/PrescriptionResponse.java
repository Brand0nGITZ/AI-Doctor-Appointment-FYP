package com.careLink.backend.dto;

import com.careLink.backend.entity.TreatmentPrescription;
import java.math.BigDecimal;
import java.util.UUID;

public record PrescriptionResponse(UUID id, String medicationCode, String medicationName, String dosage,
                                   int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
    public static PrescriptionResponse from(TreatmentPrescription item) {
        return new PrescriptionResponse(item.getId(), item.getMedicationCode(), item.getMedicationName(),
                item.getDosage(), item.getQuantity(), item.getUnitPrice(), item.getLineTotal());
    }
}
