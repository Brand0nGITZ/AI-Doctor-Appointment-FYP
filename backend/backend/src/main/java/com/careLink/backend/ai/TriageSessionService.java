package com.careLink.backend.ai;

import com.careLink.backend.entity.AiConsultation;
import com.careLink.backend.entity.AiConsultationMessage;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AiConsultationMessageRepository;
import com.careLink.backend.repository.AiConsultationRepository;
import com.careLink.backend.repository.PatientRecordRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TriageSessionService {
    static final String INITIAL_PROMPT = "Tell me the main symptom bothering you today. "
            + "I'll ask one question at a time to understand it safely.";

    static final String SAFETY_NOTICE =
            "This is an urgency suggestion from symptom assessment, not a medical diagnosis. "
            + "Seek emergency care if symptoms are severe or worsening.";

    private final PatientRecordRepository patients;
    private final AiConsultationRepository consultations;
    private final AiConsultationMessageRepository messages;

    public TriageSessionService(PatientRecordRepository patients, AiConsultationRepository consultations,
                                AiConsultationMessageRepository messages) {
        this.patients = patients;
        this.consultations = consultations;
        this.messages = messages;
    }

    @Transactional
    public TriageDtos.StartResponse start(String firebaseUid) {
        var patient = patients.findByAppUserFirebaseUid(firebaseUid)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                        "Complete patient registration before starting symptom triage."));
        var consultation = consultations.save(new AiConsultation(patient));
        messages.save(new AiConsultationMessage(consultation, "ASSISTANT", INITIAL_PROMPT, 1));
        return new TriageDtos.StartResponse(consultation.getId(), consultation.getStatus(),
                consultation.getStartedAt(), INITIAL_PROMPT);
    }

    @Transactional
    public AiChatRequest addPatientMessage(Long sessionId, String firebaseUid, String messageText) {
        var consultation = ownedActiveConsultation(sessionId, firebaseUid);
        List<AiConsultationMessage> history = messages
                .findByConsultationIdOrderBySequenceNumberAsc(sessionId);
        int sequenceNumber = nextSequence(history);
        messages.save(new AiConsultationMessage(consultation, "PATIENT", messageText, sequenceNumber));
        return toAiRequest(messageText, history);
    }

    @Transactional
    public AiChatRequest addAssistantMessage(Long sessionId, String firebaseUid, String replyText) {
        var consultation = ownedActiveConsultation(sessionId, firebaseUid);
        messages.save(new AiConsultationMessage(consultation, "ASSISTANT", replyText,
                nextSequence(messages.findByConsultationIdOrderBySequenceNumberAsc(sessionId))));
        return toAiRequest(replyText, messages.findByConsultationIdOrderBySequenceNumberAsc(sessionId));
    }

    @Transactional
    public void finalizeSession(Long sessionId, String firebaseUid, TriageResult result) {
        var consultation = ownedActiveConsultation(sessionId, firebaseUid);
        consultation.recordResult(result.urgency(), result.symptomSummary(),
                result.suggestedAction(), result.specialist());
        consultations.save(consultation);
    }

    @Transactional(readOnly = true)
    public List<TriageDtos.SessionSummaryResponse> listSessions(String firebaseUid) {
        return consultations
                .findByPatientAppUserFirebaseUidOrderByStartedAtDesc(firebaseUid).stream()
                .map(consultation -> {
                    String preview = messages
                            .findFirstByConsultationIdAndSenderTypeOrderBySequenceNumberAsc(
                                    consultation.getId(), "PATIENT")
                            .map(AiConsultationMessage::getText)
                            .orElse(TriageSessionService.INITIAL_PROMPT);
                    return new TriageDtos.SessionSummaryResponse(
                            consultation.getId(), consultation.getStatus(), consultation.getStartedAt(),
                            consultation.getCompletedAt(), consultation.getUrgencyLevel(),
                            consultation.getSymptomSummary(), consultation.getSuggestedAction(),
                            truncate(preview, 80));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TriageDtos.SessionDetailResponse sessionDetail(Long sessionId, String firebaseUid) {
        var consultation = ownedConsultation(sessionId, firebaseUid);
        List<TriageDtos.SessionMessageResponse> messageResponses = messages
                .findByConsultationIdOrderBySequenceNumberAsc(sessionId).stream()
                .map(message -> new TriageDtos.SessionMessageResponse(message.getSenderType(),
                        message.getText(), message.getSequenceNumber(), message.getCreatedAt()))
                .toList();
        return new TriageDtos.SessionDetailResponse(consultation.getId(), consultation.getStatus(),
                consultation.getStartedAt(), consultation.getCompletedAt(),
                consultation.getUrgencyLevel(), consultation.getSymptomSummary(),
                consultation.getSuggestedAction(), consultation.getSpecialist(), messageResponses);
    }

    @Transactional(readOnly = true)
    public TriageDtos.SummaryResponse summary(Long sessionId, String firebaseUid) {
        var consultation = ownedConsultation(sessionId, firebaseUid);
        if (!"COMPLETED".equals(consultation.getStatus()) || consultation.getUrgencyLevel() == null) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "The symptom assessment for this session is not complete yet.");
        }
        return new TriageDtos.SummaryResponse(consultation.getId(), consultation.getStatus(),
                consultation.getUrgencyLevel(), consultation.getSuggestedAction(),
                consultation.getSymptomSummary(), false, SAFETY_NOTICE);
    }

    private AiChatRequest toAiRequest(String latestText, List<AiConsultationMessage> history) {
        List<AiChatMessage> aiHistory = history.stream()
                .filter(message -> !"SYSTEM".equals(message.getSenderType()))
                .map(message -> new AiChatMessage(
                        "PATIENT".equals(message.getSenderType()) ? "user" : "assistant",
                        message.getText()))
                .skip(Math.max(0, history.size() - 20L))
                .toList();
        return new AiChatRequest(latestText, aiHistory);
    }

    private AiConsultation ownedConsultation(Long sessionId, String firebaseUid) {
        return consultations.findByIdAndPatientAppUserFirebaseUid(sessionId, firebaseUid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Triage session was not found."));
    }

    private AiConsultation ownedActiveConsultation(Long sessionId, String firebaseUid) {
        var consultation = ownedConsultation(sessionId, firebaseUid);
        if (!"ACTIVE".equals(consultation.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "This triage session is no longer active.");
        }
        return consultation;
    }

    private int nextSequence(List<AiConsultationMessage> history) {
        return history.isEmpty() ? 1 : history.getLast().getSequenceNumber() + 1;
    }

    private static String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength - 3) + "...";
    }
}
