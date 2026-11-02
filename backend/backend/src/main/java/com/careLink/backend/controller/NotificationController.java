package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.PatientNotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final PatientNotificationService service;

    public NotificationController(PatientNotificationService service) { this.service = service; }

    @PutMapping("/device")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerDevice(@AuthenticationPrincipal ClinicPrincipal principal,
            @Valid @RequestBody DeviceRegistrationRequest request) {
        service.registerDevice(principal, request);
    }

    @DeleteMapping("/device")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregisterDevice(@AuthenticationPrincipal ClinicPrincipal principal, @RequestParam String token) {
        service.unregisterDevice(principal, token);
    }

    @GetMapping("/preferences")
    public ReminderPreferenceResponse preferences(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.preferences(principal);
    }

    @PutMapping("/preferences")
    public ReminderPreferenceResponse updatePreferences(@AuthenticationPrincipal ClinicPrincipal principal,
            @Valid @RequestBody ReminderPreferenceRequest request) {
        return service.updatePreferences(principal, request);
    }
}
