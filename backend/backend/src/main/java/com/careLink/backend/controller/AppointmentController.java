package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.AppointmentService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentService service;
    public AppointmentController(AppointmentService service) { this.service = service; }

    @GetMapping
    List<AppointmentResponse> list(@AuthenticationPrincipal ClinicPrincipal principal,
                                   @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.list(principal, from, to);
    }

    @GetMapping("/walk-in-options")
    WalkInOptionsResponse options(@AuthenticationPrincipal ClinicPrincipal principal,
                                  @RequestParam LocalDate date, @RequestParam LocalTime arrivalTime) {
        return service.options(principal, date, arrivalTime);
    }

    @PostMapping("/walk-ins")
    ResponseEntity<AppointmentResponse> register(@AuthenticationPrincipal ClinicPrincipal principal,
                                                  @Valid @RequestBody WalkInRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registerWalkIn(principal, request));
    }
}
