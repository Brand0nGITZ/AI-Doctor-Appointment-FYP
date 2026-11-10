package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.PatientBookingService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patient-booking")
public class PatientBookingController {
    private final PatientBookingService service;

    public PatientBookingController(PatientBookingService service) { this.service = service; }

    @GetMapping("/doctors")
    List<PatientDoctorResponse> doctors(@AuthenticationPrincipal ClinicPrincipal principal,
                                        @RequestParam(required = false) LocalDate from,
                                        @RequestParam(required = false) LocalDate to,
                                        @RequestParam(required = false) Long triageSessionId,
                                        @RequestParam(required = false) Double latitude,
                                        @RequestParam(required = false) Double longitude) {
        return service.doctors(principal, from, to, triageSessionId, latitude, longitude);
    }

    @GetMapping("/doctors/{doctorId}/slots")
    List<PatientSlotResponse> slots(@AuthenticationPrincipal ClinicPrincipal principal,
                                    @PathVariable UUID doctorId,
                                    @RequestParam(required = false) LocalDate from,
                                    @RequestParam(required = false) LocalDate to) {
        return service.slots(principal, doctorId, from, to);
    }

    @PostMapping("/appointments")
    ResponseEntity<PatientBookingResponse> book(@AuthenticationPrincipal ClinicPrincipal principal,
                                                 @Valid @RequestBody PatientBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.book(principal, request));
    }

    @GetMapping("/appointments")
    List<PatientBookingResponse> appointments(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.appointments(principal);
    }

    @PatchMapping("/appointments/{appointmentId}/cancel")
    PatientBookingResponse cancel(@AuthenticationPrincipal ClinicPrincipal principal,
                                  @PathVariable UUID appointmentId) {
        return service.cancel(principal, appointmentId);
    }

    @PatchMapping("/appointments/{appointmentId}/reschedule")
    PatientBookingResponse reschedule(@AuthenticationPrincipal ClinicPrincipal principal,
                                      @PathVariable UUID appointmentId,
                                      @Valid @RequestBody PatientRescheduleRequest request) {
        return service.reschedule(principal, appointmentId, request);
    }

    @GetMapping("/appointments/{appointmentId}")
    PatientBookingResponse appointment(@AuthenticationPrincipal ClinicPrincipal principal,
                                       @PathVariable UUID appointmentId) {
        return service.appointment(principal, appointmentId);
    }
}
