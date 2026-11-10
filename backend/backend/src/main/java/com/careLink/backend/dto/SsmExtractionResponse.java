package com.careLink.backend.dto;

import com.careLink.backend.service.SsmDocumentReader.SsmDetails;

/** Fields read from an uploaded SSM document, used to fill in the registration form. Any of them may be null. */
public record SsmExtractionResponse(boolean recognised, String registrationNumber, String oldRegistrationNumber,
                                    String entityName, String address, String postcode, String city, String state,
                                    String ownerName, String expiryDate, String message) {
    public static SsmExtractionResponse from(SsmDetails details) {
        boolean anything = details.hasNumber() || details.entityName() != null || details.address() != null;
        String message = !details.looksLikeSsm() && !anything
                ? "This file does not look like an SSM document. Upload the SSM certificate or e-Info profile."
                : anything ? "Details read from your SSM document. Check each filled-in field before continuing."
                : "The SSM document was recognised, but no details could be read. Upload a clearer copy or type them in.";
        return new SsmExtractionResponse(details.looksLikeSsm(), details.registrationNumber(), details.oldRegistrationNumber(),
                details.entityName(), details.address(), details.postcode(), details.city(), details.state(),
                details.ownerName(), details.expiryDate() == null ? null : details.expiryDate().toString(), message);
    }
}
