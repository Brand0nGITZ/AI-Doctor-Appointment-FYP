package com.careLink.backend.controller;

import com.careLink.backend.dto.MedicalReportResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.DoctorMedicalReportService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriUtils;

@RestController
@RequestMapping("/api/doctor-consultations/{appointmentId}/medical-reports")
public class DoctorMedicalReportController {
    private final DoctorMedicalReportService service;

    public DoctorMedicalReportController(DoctorMedicalReportService service) { this.service = service; }

    @GetMapping
    List<MedicalReportResponse> list(@AuthenticationPrincipal ClinicPrincipal principal,
                                    @PathVariable UUID appointmentId) {
        return service.list(principal, appointmentId);
    }

    @GetMapping("/{reportId}/file")
    ResponseEntity<byte[]> file(@AuthenticationPrincipal ClinicPrincipal principal,
                                @PathVariable UUID appointmentId, @PathVariable UUID reportId) {
        var file = service.file(principal, appointmentId, reportId);
        String filename = UriUtils.encodePathSegment(file.filename().replaceAll("[\\r\\n]", "_"), StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + filename)
                .body(file.content());
    }
}
