package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.TreatmentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/treatments")
public class TreatmentController {
    private final TreatmentService service;
    public TreatmentController(TreatmentService service) { this.service = service; }

    @GetMapping("/catalog")
    TreatmentCatalogResponse catalog(@AuthenticationPrincipal ClinicPrincipal principal, @RequestParam UUID appointmentId) {
        return service.catalog(principal, appointmentId);
    }

    @GetMapping
    List<TreatmentResponse> list(@AuthenticationPrincipal ClinicPrincipal principal) { return service.list(principal); }

    /** Medical reports patients asked this doctor for and are still waiting on (CLI-142). */
    @GetMapping("/report-requests")
    List<TreatmentResponse> reportRequests(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.waitingReportRequests(principal);
    }

    @PostMapping
    ResponseEntity<TreatmentResponse> create(@AuthenticationPrincipal ClinicPrincipal principal,
                                              @Valid @RequestBody TreatmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(principal, request));
    }

    @PutMapping("/{id}")
    TreatmentResponse update(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id,
                             @Valid @RequestBody TreatmentRequest request) { return service.update(principal, id, request); }

    @PutMapping("/{id}/medical-report")
    TreatmentResponse writeMedicalReport(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id,
                                         @Valid @RequestBody TreatmentMedicalReportRequest request) {
        return service.writeMedicalReport(principal, id, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id) {
        service.delete(principal, id);
        return ResponseEntity.noContent().build();
    }
}
