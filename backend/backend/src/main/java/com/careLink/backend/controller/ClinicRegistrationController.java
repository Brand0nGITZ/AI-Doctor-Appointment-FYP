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
}
