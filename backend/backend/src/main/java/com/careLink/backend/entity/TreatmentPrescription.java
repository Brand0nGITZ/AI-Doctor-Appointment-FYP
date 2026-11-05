package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "treatment_prescriptions")
public class TreatmentPrescription {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "treatment_id", nullable = false)
    private Treatment treatment;
    @Column(name = "medication_code", nullable = false, length = 40) private String medicationCode;
    @Column(name = "medication_name", nullable = false, length = 150) private String medicationName;
    @Column(nullable = false, length = 150) private String dosage;
    @Column(nullable = false) private int quantity;
    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2) private BigDecimal unitPrice;
    @Column(name = "line_total", nullable = false, precision = 10, scale = 2) private BigDecimal lineTotal;

    protected TreatmentPrescription() {}

    public TreatmentPrescription(String medicationCode, String medicationName, String dosage,
                                 int quantity, BigDecimal unitPrice) {
        this.id = UUID.randomUUID();
        this.medicationCode = medicationCode;
        this.medicationName = medicationName;
        this.dosage = dosage;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public void attachTo(Treatment treatment) { this.treatment = treatment; }
    public UUID getId() { return id; }
    public Treatment getTreatment() { return treatment; }
    public String getMedicationCode() { return medicationCode; }
    public String getMedicationName() { return medicationName; }
    public String getDosage() { return dosage; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
