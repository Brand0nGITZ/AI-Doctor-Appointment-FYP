package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.ClinicRegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/clinic-registration")
public class ClinicRegistrationController {
    private final ClinicRegistrationService service;
    public ClinicRegistrationController(ClinicRegistrationService service) { this.service = service; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ClinicProfileResponse> register(@AuthenticationPrincipal ClinicPrincipal principal,
                                                    @Valid @RequestPart("data") ClinicRegistrationRequest request,
                                                    @RequestPart("businessRegistration") MultipartFile businessRegistration,
                                                    @RequestPart("practiceLicence") MultipartFile practiceLicence) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.register(principal, request, businessRegistration, practiceLicence));
    }

    /** Reads an SSM document to fill in the form. Open to visitors, who only create their account on submit. */
    @PostMapping(path = "/ssm-extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    SsmExtractionResponse readSsm(@RequestPart("file") MultipartFile file) {
        return service.readSsm(file);
    }

    /** Corrected documents for an application that CareLink asked for more information on. */
    @PutMapping(path = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ClinicProfileResponse resubmit(@AuthenticationPrincipal ClinicPrincipal principal,
                                   @RequestPart(value = "registrationNumber", required = false) String registrationNumber,
                                   @RequestPart(value = "businessRegistration", required = false) MultipartFile businessRegistration,
                                   @RequestPart(value = "practiceLicence", required = false) MultipartFile practiceLicence) {
        return service.resubmit(principal, registrationNumber, businessRegistration, practiceLicence);
    }

    /** Removes the signed-in clinic's rejected application, its account and documents, so it can register again. */
    @DeleteMapping
    ResponseEntity<Void> discardRejected(@AuthenticationPrincipal ClinicPrincipal principal) {
        service.discardRejected(principal);
        return ResponseEntity.noContent().build();
    }
}
