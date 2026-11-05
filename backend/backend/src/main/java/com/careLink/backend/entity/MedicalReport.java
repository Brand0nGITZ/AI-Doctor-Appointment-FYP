package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "medical_reports")
public class MedicalReport {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientRecord patient;
    @Column(nullable = false, length = 200) private String title;
    @Column(nullable = false, length = 200) private String provider;
    @Column(name = "report_date", nullable = false) private LocalDate reportDate;
    @Column(nullable = false, length = 40) private String category;
    @Column(name = "original_filename", nullable = false) private String originalFilename;
    @Column(name = "content_type", nullable = false, length = 80) private String contentType;
    @Column(name = "file_size", nullable = false) private long fileSize;
    @Column(name = "object_path", nullable = false, unique = true, columnDefinition = "text") private String objectPath;
    @Column(name = "processing_status", nullable = false, length = 20) private String processingStatus;
    @Column(name = "extracted_text", columnDefinition = "text") private String extractedText;
    @Column(name = "extracted_data", columnDefinition = "text") private String extractedData;
    @Column(name = "error_message", length = 500) private String errorMessage;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected MedicalReport() {}

    public MedicalReport(PatientRecord patient, String title, String provider, LocalDate reportDate,
                         String category, String originalFilename, String contentType, long fileSize,
                         String objectPath) {
        id = UUID.randomUUID();
        this.patient = patient;
        this.title = title.trim();
        this.provider = provider.trim();
        this.reportDate = reportDate;
        this.category = category.trim();
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.objectPath = objectPath;
        processingStatus = "PROCESSING";
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    public void complete(String text, String data) {
        processingStatus = "READY";
        extractedText = text;
        extractedData = data;
        errorMessage = null;
        updatedAt = Instant.now();
    }

    public void fail(String message) {
        processingStatus = "FAILED";
        errorMessage = message == null || message.isBlank() ? "OCR processing failed." : message;
        updatedAt = Instant.now();
    }

    public void updateMetadata(String title, String provider, LocalDate reportDate, String category) {
        this.title = title.trim();
        this.provider = provider.trim();
        this.reportDate = reportDate;
        this.category = category.trim();
        updatedAt = Instant.now();
    }

    public void updateExtractedData(String data) {
        extractedData = data;
        updatedAt = Instant.now();
    }

    public void complete(String title, String provider, LocalDate reportDate, String category,
            String text, String data) {
        updateMetadata(title, provider, reportDate, category);
        complete(text, data);
    }

    public UUID getId() { return id; }
    public PatientRecord getPatient() { return patient; }
    public String getTitle() { return title; }
    public String getProvider() { return provider; }
    public LocalDate getReportDate() { return reportDate; }
    public String getCategory() { return category; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getFileSize() { return fileSize; }
    public String getObjectPath() { return objectPath; }
    public String getProcessingStatus() { return processingStatus; }
    public String getExtractedText() { return extractedText; }
    public String getExtractedData() { return extractedData; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
