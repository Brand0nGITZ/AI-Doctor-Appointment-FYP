package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record ClinicRegistrationRequest(
        @NotBlank @Size(max = 200) String clinicName,
        @NotBlank @Size(max = 80) String registrationNumber,
        @NotBlank @Email @Size(max = 255) String clinicEmail,
        @NotBlank @Size(max = 30) String phoneNumber,
        @NotBlank String address,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Size(max = 20) String postcode,
        @NotEmpty List<@NotBlank @Size(max = 80) String> specialities,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 4000) String operatingHours,
        /** The clinic owner or person in charge, so CareLink can contact them without searching SSM. */
        @NotBlank(message = "Enter the owner or person in charge.") @Size(max = 150) String ownerName,
        @NotBlank(message = "Enter the owner's email.") @Email(message = "Enter a valid email for the owner.") @Size(max = 255) String ownerEmail,
        @NotBlank(message = "Enter the owner's phone number.") @Size(max = 30) String ownerPhone,
        /** Weekly lunch breaks, "Monday: 13:00-14:00; ...", in the same format as the clinic profile. */
        @Size(max = 4000) String breakHours,
        /** The SSM business expiry date read from the uploaded document, for display; the check re-reads the document. */
        @Size(max = 20) String ssmExpiryDate
) {
    public ClinicRegistrationRequest(String clinicName, String registrationNumber, String clinicEmail, String phoneNumber,
                                     String address, String city, String state, String postcode, List<String> specialities,
                                     String description, String operatingHours) {
        this(clinicName, registrationNumber, clinicEmail, phoneNumber, address, city, state, postcode, specialities,
                description, operatingHours, null, null, null, null, null);
    }
}
