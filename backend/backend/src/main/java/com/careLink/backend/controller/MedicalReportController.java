package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.MedicalReportService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/records")
public class MedicalReportController {
    private final MedicalReportService service;
    public MedicalReportController(MedicalReportService service) { this.service = service; }

    @GetMapping
    public List<MedicalReportResponse> list(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.list(principal);
    }

    @GetMapping("/{id}")
    public MedicalReportResponse get(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id) {
        return service.get(principal, id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MedicalReportResponse upload(@AuthenticationPrincipal ClinicPrincipal principal,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestPart(value = "files", required = false) java.util.List<MultipartFile> files,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) LocalDate reportDate,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "false") boolean consentToProcess) {
        // "files" carries several photos of one report's pages, in order; they are stored as one PDF.
        java.util.List<MultipartFile> pages = new java.util.ArrayList<>();
        if (file != null) pages.add(file);
        if (files != null) pages.addAll(files);
        return service.upload(principal, com.careLink.backend.service.ReportPageCombiner.combine(pages), title, provider,
                reportDate, category, consentToProcess);
    }

    @PatchMapping("/{id}")
    public MedicalReportResponse update(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id,
            @Valid @RequestBody MedicalReportUpdateRequest request) {
        return service.update(principal, id, request);
    }

    @PatchMapping("/{id}/values")
    public MedicalReportResponse updateValues(@AuthenticationPrincipal ClinicPrincipal principal,
            @PathVariable UUID id, @Valid @RequestBody MedicalReportValuesUpdateRequest request) {
        return service.updateValues(principal, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID id) {
        service.delete(principal, id);
    }
}
