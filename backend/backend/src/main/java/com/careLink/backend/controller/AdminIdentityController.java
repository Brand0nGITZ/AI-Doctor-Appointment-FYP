package com.careLink.backend.controller;

import com.careLink.backend.auth.AuthService;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import com.careLink.backend.dto.AdminIdentityResponse;
import com.careLink.backend.service.AdminClinicReviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminIdentityController {
    private final AdminClinicReviewService reviews;
    private final FirebaseTokenVerifier tokens;

    public AdminIdentityController(AdminClinicReviewService reviews, FirebaseTokenVerifier tokens) {
        this.reviews = reviews;
        this.tokens = tokens;
    }

    @GetMapping("/me")
    AdminIdentityResponse me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String firebaseUid = tokens.verify(AuthService.bearer(authorization)).uid();
        return reviews.identity(firebaseUid);
    }
}
