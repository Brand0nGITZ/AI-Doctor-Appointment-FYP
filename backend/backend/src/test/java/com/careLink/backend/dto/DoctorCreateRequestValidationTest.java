package com.careLink.backend.dto;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

class DoctorCreateRequestValidationTest {
    private final jakarta.validation.Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsCommonMalaysianMobileFormats() {
        assertTrue(violations("+6012 345 6789").isEmpty());
        assertTrue(violations("012-3456789").isEmpty());
        assertTrue(violations("").isEmpty());
    }

    @Test
    void rejectsNonMalaysianOrMalformedPhoneNumber() {
        assertFalse(violations("+65 8123 4567").isEmpty());
        assertFalse(violations("01234").isEmpty());
    }

    private java.util.Set<jakarta.validation.ConstraintViolation<DoctorCreateRequest>> violations(String phone) {
        return validator.validate(new DoctorCreateRequest("DR TEST", "doctor@example.com", phone,
                "FULL", "12345", "General Practice"));
    }
}
