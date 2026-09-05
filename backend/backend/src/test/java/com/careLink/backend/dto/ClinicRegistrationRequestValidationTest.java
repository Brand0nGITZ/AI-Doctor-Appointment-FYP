package com.careLink.backend.dto;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClinicRegistrationRequestValidationTest {
    @Test
    void rejectsInvalidEmailAndMissingRequiredValues() {
        var request = new ClinicRegistrationRequest("", "REG-1", "not-an-email", "+6012", "Address",
                "City", "State", "50000", List.of("General Practice"), null, "Mon-Fri");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var fields = factory.getValidator().validate(request).stream()
                    .map(violation -> violation.getPropertyPath().toString()).toList();
            assertTrue(fields.contains("clinicName"));
            assertTrue(fields.contains("clinicEmail"));
        }
    }
}
