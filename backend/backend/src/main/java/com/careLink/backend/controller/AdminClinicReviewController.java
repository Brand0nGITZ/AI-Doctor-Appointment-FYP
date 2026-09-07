package com.careLink.backend.controller;

import com.careLink.backend.auth.AuthService;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import com.careLink.backend.dto.AdminClinicApplicationResponse;
import com.careLink.backend.dto.ClinicVerificationDecisionRequest;
import com.careLink.backend.service.AdminClinicReviewService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/clinic-applications")
public class AdminClinicReviewController {
    private final AdminClinicReviewService reviews;
    private final FirebaseTokenVerifier tokens;

    public AdminClinicReviewController(AdminClinicReviewService reviews, FirebaseTokenVerifier tokens) {
        this.reviews = reviews;
        this.tokens = tokens;
    }

    @GetMapping
    List<AdminClinicApplicationResponse> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status) {
        return reviews.list(uid(authorization), status);
    }

    @GetMapping("/{clinicId}")
    AdminClinicApplicationResponse detail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable UUID clinicId) {
        return reviews.detail(uid(authorization), clinicId);
    }

    @GetMapping("/{clinicId}/credential")
    ResponseEntity<byte[]> credential(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable UUID clinicId,
            @RequestParam(defaultValue = "BUSINESS_REGISTRATION") String type) {
        var file = reviews.credential(uid(authorization), clinicId, type);
        return ResponseEntity.ok().contentType(file.contentType())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.filename()).build().toString())
                .body(file.content());
    }

    @PatchMapping("/{clinicId}/decision")
    AdminClinicApplicationResponse decide(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable UUID clinicId,
            @Valid @RequestBody ClinicVerificationDecisionRequest request) {
        return reviews.decide(uid(authorization), clinicId, request);
    }

    private String uid(String authorization) {
        return tokens.verify(AuthService.bearer(authorization)).uid();
    }
}
