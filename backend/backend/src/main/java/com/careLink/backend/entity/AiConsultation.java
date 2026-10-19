package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ai_consultations")
public class AiConsultation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ai_consultation_id")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientRecord patient;
    @Column(name = "consultation_status", nullable = false, length = 30)
    private String status;
    @Column(name = "started_at", nullable = false)
    private Instant startedAt;
    @Column(name = "completed_at")
    private Instant completedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "urgency_level", length = 20)
    private String urgencyLevel;
    @Column(name = "symptom_summary", length = 500)
    private String symptomSummary;
    @Column(name = "suggested_action", length = 500)
    private String suggestedAction;
    @Column(name = "specialist", length = 100)
    private String specialist;
    @Column(name = "assessment_snapshot", columnDefinition = "TEXT")
    private String assessmentSnapshot;
    @Column(name = "triage_rationale", length = 1000)
    private String triageRationale;
    @Column(name = "ai_model", length = 100)
    private String aiModel;
    @Column(name = "prompt_version", length = 60)
    private String promptVersion;

    protected AiConsultation() {}

    public AiConsultation(PatientRecord patient) {
        this.patient = patient;
        this.status = "ACTIVE";
        this.startedAt = Instant.now();
        this.createdAt = this.startedAt;
    }

    public void recordResult(String urgencyLevel, String symptomSummary,
            String suggestedAction, String specialist) {
        recordResult(urgencyLevel, symptomSummary, suggestedAction, specialist,
                null, null, null, null);
    }

    public void recordResult(String urgencyLevel, String symptomSummary,
            String suggestedAction, String specialist, String assessmentSnapshot,
            String triageRationale, String aiModel, String promptVersion) {
        this.urgencyLevel = urgencyLevel;
        this.symptomSummary = symptomSummary;
        this.suggestedAction = suggestedAction;
        this.specialist = specialist;
        this.assessmentSnapshot = assessmentSnapshot;
        this.triageRationale = triageRationale;
        this.aiModel = aiModel;
        this.promptVersion = promptVersion;
        this.status = "COMPLETED";
        this.completedAt = Instant.now();
    }

    public Long getId() { return id; }
    public PatientRecord getPatient() { return patient; }
    public String getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public String getUrgencyLevel() { return urgencyLevel; }
    public String getSymptomSummary() { return symptomSummary; }
    public String getSuggestedAction() { return suggestedAction; }
    public String getSpecialist() { return specialist; }
    public String getAssessmentSnapshot() { return assessmentSnapshot; }
    public String getTriageRationale() { return triageRationale; }
    public String getAiModel() { return aiModel; }
    public String getPromptVersion() { return promptVersion; }
}
