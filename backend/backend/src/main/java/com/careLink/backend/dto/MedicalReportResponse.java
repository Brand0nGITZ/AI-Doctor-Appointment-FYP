package com.careLink.backend.dto;

import com.careLink.backend.entity.MedicalReport;
import java.time.*;
import java.util.UUID;

public record MedicalReportResponse(
        UUID id, String title, String provider, LocalDate reportDate, String category,
        String originalFilename, String contentType, long fileSize, String status,
        String extractedText, String extractedData, String errorMessage, Instant createdAt) {
    public static MedicalReportResponse from(MedicalReport report) {
        return new MedicalReportResponse(report.getId(), report.getTitle(), report.getProvider(),
                report.getReportDate(), report.getCategory(), report.getOriginalFilename(),
                report.getContentType(), report.getFileSize(), report.getProcessingStatus(),
                report.getExtractedText(), report.getExtractedData(), report.getErrorMessage(),
                report.getCreatedAt());
    }
}
