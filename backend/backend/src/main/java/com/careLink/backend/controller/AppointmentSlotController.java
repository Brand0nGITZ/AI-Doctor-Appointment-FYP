package com.careLink.backend.controller;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.dto.AppointmentSlotResponse;
import com.careLink.backend.dto.SlotBatchRequest;
import com.careLink.backend.dto.SlotBatchResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.AppointmentSlotService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic-slots")
public class AppointmentSlotController {
    private final AppointmentSlotService service;
    public AppointmentSlotController(AppointmentSlotService service) { this.service = service; }

    @GetMapping
    List<AppointmentSlotResponse> list(@AuthenticationPrincipal ClinicPrincipal principal,
                                       @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.list(principal, from, to);
    }

    @PostMapping
    ResponseEntity<AppointmentSlotResponse> create(@AuthenticationPrincipal ClinicPrincipal principal,
                                                    @Valid @RequestBody AppointmentSlotRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(principal, request));
    }

    /** Creates the same slots on every open day in a date range; closed days and slots outside hours are skipped. */
    @PostMapping("/batch")
    SlotBatchResponse createBatch(@AuthenticationPrincipal ClinicPrincipal principal,
                                  @Valid @RequestBody SlotBatchRequest request) {
        return service.createBatch(principal, request);
    }

    @PutMapping("/{slotId}")
    AppointmentSlotResponse update(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID slotId,
                                   @Valid @RequestBody AppointmentSlotRequest request) {
        return service.update(principal, slotId, request);
    }

    @DeleteMapping("/{slotId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID slotId) {
        service.delete(principal, slotId);
        return ResponseEntity.noContent().build();
    }
}
