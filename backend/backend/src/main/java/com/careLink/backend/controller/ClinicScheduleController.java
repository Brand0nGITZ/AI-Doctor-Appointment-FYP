package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.ClinicScheduleService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic-schedule-exceptions")
public class ClinicScheduleController {
    private final ClinicScheduleService service;
    public ClinicScheduleController(ClinicScheduleService service) { this.service = service; }

    @GetMapping
    List<ClinicScheduleExceptionResponse> list(@AuthenticationPrincipal ClinicPrincipal principal,
                                               @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.list(principal, from, to);
    }

    @PutMapping("/{date}")
    ClinicScheduleExceptionResponse save(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable LocalDate date,
                                         @Valid @RequestBody ClinicScheduleExceptionRequest request) {
        return service.save(principal, date, request);
    }

    @DeleteMapping("/{date}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable LocalDate date) { service.delete(principal, date); }
}
