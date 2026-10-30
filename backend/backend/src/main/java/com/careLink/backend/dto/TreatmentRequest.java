package com.careLink.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TreatmentRequest(
        @NotNull UUID appointmentId,
        @NotBlank @Size(max = 40) String patientReference,
        @NotBlank @Size(max = 150) String patientName,
        @NotBlank @Size(max = 150) String doctorName,
        @NotNull @PastOrPresent LocalDate visitDate,
        @NotBlank @Size(max = 300) String diagnosis,
        @Size(max = 4000) String clinicalNotes,
        @NotNull @DecimalMin("0.00") @DecimalMax("99999.99") BigDecimal consultationFee,
        @NotNull @Size(min = 1, max = 12) List<@Valid PrescriptionRequest> prescriptions
) {}
