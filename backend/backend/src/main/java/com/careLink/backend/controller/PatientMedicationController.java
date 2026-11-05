package com.careLink.backend.controller;

import com.careLink.backend.dto.MedicationScheduleResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.MedicationReminderService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patient-medications")
public class PatientMedicationController {
    private final MedicationReminderService service;

    public PatientMedicationController(MedicationReminderService service) { this.service = service; }

    @GetMapping("/today")
    public MedicationScheduleResponse today(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.schedule(principal, Instant.now());
    }

    @PostMapping("/doses/{doseId}/taken")
    public MedicationScheduleResponse markTaken(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID doseId) {
        return service.markTaken(principal, doseId, Instant.now());
    }

    @PostMapping("/snooze")
    public MedicationScheduleResponse snooze(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.snooze(principal, Instant.now());
    }
}
