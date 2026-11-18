package com.careLink.backend.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.AiConsultation;
import com.careLink.backend.entity.AiConsultationMessage;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.repository.AiConsultationMessageRepository;
import com.careLink.backend.repository.AiConsultationRepository;
import com.careLink.backend.repository.PatientRecordRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class TriageSessionServiceTest {
    private final PatientRecordRepository patients = mock(PatientRecordRepository.class);
    private final AiConsultationRepository consultations = mock(AiConsultationRepository.class);
    private final AiConsultationMessageRepository messages = mock(AiConsultationMessageRepository.class);
    private TriageSessionService service;

    @BeforeEach
    void setUp() {
        service = new TriageSessionService(patients, consultations, messages, JsonMapper.builder().build());
    }

    @Test
    void startsPersistedConsultationForFirebasePatient() {
        var patient = patient();
        when(patients.findByAppUserFirebaseUid("patient-uid")).thenReturn(Optional.of(patient));
        when(consultations.save(any(AiConsultation.class))).thenAnswer(invocation -> {
            AiConsultation consultation = invocation.getArgument(0);
            ReflectionTestUtils.setField(consultation, "id", 73L);
            return consultation;
        });

        var response = service.start("patient-uid");

        assertEquals(73L, response.sessionId());
        assertEquals("ACTIVE", response.status());
        assertEquals(TriageSessionService.INITIAL_PROMPT, response.initialPrompt());
        ArgumentCaptor<AiConsultationMessage> message = ArgumentCaptor.forClass(AiConsultationMessage.class);
        verify(messages).save(message.capture());
        assertEquals("ASSISTANT", message.getValue().getSenderType());
        assertEquals(1, message.getValue().getSequenceNumber());
    }

    @Test
    void buildsGeminiHistoryFromPersistedMessages() {
        var consultation = consultation();
        var initial = new AiConsultationMessage(
                consultation, "ASSISTANT", TriageSessionService.INITIAL_PROMPT, 1);
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));
        when(messages.findByConsultationIdOrderBySequenceNumberAsc(73L))
                .thenReturn(List.of(initial));

        AiChatRequest request = service.addPatientMessage(73L, "patient-uid", "Headache");

        assertEquals("Headache", request.message());
        assertEquals(1, request.history().size());
        assertEquals("assistant", request.history().getFirst().role());
        assertEquals(19, request.patientContext().age());
        ArgumentCaptor<AiConsultationMessage> saved = ArgumentCaptor.forClass(AiConsultationMessage.class);
        verify(messages).save(saved.capture());
        assertEquals("PATIENT", saved.getValue().getSenderType());
        assertEquals(2, saved.getValue().getSequenceNumber());
    }

    @Test
    void sendsTheWholeChatSoTheOpeningComplaintIsNotForgotten() {
        var consultation = consultation();
        var history = new java.util.ArrayList<AiConsultationMessage>();
        history.add(new AiConsultationMessage(
                consultation, "ASSISTANT", TriageSessionService.INITIAL_PROMPT, 1));
        history.add(new AiConsultationMessage(consultation, "PATIENT", "Diarrhea and headache", 2));
        for (int sequence = 3; sequence <= 31; sequence++) {
            history.add(new AiConsultationMessage(consultation,
                    sequence % 2 == 1 ? "ASSISTANT" : "PATIENT", "message " + sequence, sequence));
        }
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));
        when(messages.findByConsultationIdOrderBySequenceNumberAsc(73L)).thenReturn(history);

        AiChatRequest request = service.addPatientMessage(73L, "patient-uid", "More than a week ago");

        assertEquals(31, request.history().size());
        assertEquals("Diarrhea and headache", request.history().get(1).text());
    }

    @Test
    void finalizeSessionPersistsResultAndCompletesConsultation() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));

        service.finalizeSession(73L, "patient-uid",
                TriageResult.urgent("Headache for 2 days, moderate severity."),
                "{\"symptoms\":[{\"name\":\"headache\"}]}",
                "Persistent moderate headache warrants timely clinical review.",
                "gemini-test", "adaptive-triage-v1");

        assertEquals("COMPLETED", consultation.getStatus());
        assertEquals("URGENT", consultation.getUrgencyLevel());
        assertEquals("General Practitioner", consultation.getSpecialist());
        assertTrue(consultation.getAssessmentSnapshot().contains("headache"));
        assertTrue(consultation.getTriageRationale().contains("timely clinical review"));
        assertEquals("gemini-test", consultation.getAiModel());
        assertEquals("adaptive-triage-v1", consultation.getPromptVersion());
        assertNotNull(consultation.getCompletedAt());
        verify(consultations).save(consultation);
    }

    @Test
    void listSessionsUsesFirstPatientMessageAsPreview() {
        var consultation = consultation();
        when(consultations.findByPatientAppUserFirebaseUidOrderByStartedAtDesc("patient-uid"))
                .thenReturn(List.of(consultation));
        when(messages.findFirstByConsultationIdAndSenderTypeOrderBySequenceNumberAsc(73L, "PATIENT"))
                .thenReturn(Optional.of(new AiConsultationMessage(
                        consultation, "PATIENT", "My head hurts badly", 2)));

        var summaries = service.listSessions("patient-uid");

        assertEquals(1, summaries.size());
        assertEquals(73L, summaries.getFirst().sessionId());
        assertEquals("My head hurts badly", summaries.getFirst().preview());
        assertEquals("ACTIVE", summaries.getFirst().status());
    }

    @Test
    void sessionDetailReturnsMessagesInOrder() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));
        when(messages.findByConsultationIdOrderBySequenceNumberAsc(73L))
                .thenReturn(List.of(
                        new AiConsultationMessage(consultation, "ASSISTANT",
                                TriageSessionService.INITIAL_PROMPT, 1),
                        new AiConsultationMessage(consultation, "PATIENT", "Headache", 2)));

        var detail = service.sessionDetail(73L, "patient-uid");

        assertEquals(73L, detail.sessionId());
        assertEquals(2, detail.messages().size());
        assertEquals("PATIENT", detail.messages().getLast().senderType());
    }

    @Test
    void sessionDetailReturnsRationaleAndSymptomProfileFromSnapshot() {
        var consultation = consultation();
        consultation.recordResult("ROUTINE", "Itchy forearm rash for two weeks.", TriageResult.ROUTINE_ACTION,
                "Dermatology", """
                {"symptoms":[{"name":"rash","status":"PRESENT","primary":true,"duration":"2 weeks"},
                             {"name":"fever","status":"DENIED","primary":false}]}
                """, "Localised skin complaint without red flags.", "gemini-3.5-flash-lite", "v1");
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));
        when(messages.findByConsultationIdOrderBySequenceNumberAsc(73L)).thenReturn(List.of());

        var detail = service.sessionDetail(73L, "patient-uid");

        assertEquals("Localised skin complaint without red flags.", detail.rationale());
        assertEquals(2, detail.symptoms().size());
        assertEquals("2 weeks", detail.symptoms().getFirst().duration());
        assertEquals("DENIED", detail.symptoms().getLast().status());
    }

    @Test
    void sessionDetailToleratesSessionsWithoutSnapshot() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));
        when(messages.findByConsultationIdOrderBySequenceNumberAsc(73L)).thenReturn(List.of());

        assertTrue(service.sessionDetail(73L, "patient-uid").symptoms().isEmpty());
    }

    @Test
    void finalizeSessionTruncatesTextToColumnLimits() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));

        service.finalizeSession(73L, "patient-uid",
                new TriageResult("ROUTINE", "s".repeat(700), "a".repeat(600), "ENT"),
                "{}", "r".repeat(1200), "model", "v1");

        assertEquals(500, consultation.getSymptomSummary().length());
        assertEquals(500, consultation.getSuggestedAction().length());
        assertEquals(1000, consultation.getTriageRationale().length());
    }

    @Test
    void summaryRequiresCompletedSession() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));

        var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                () -> service.summary(73L, "patient-uid"));
        assertEquals(409, error.getStatus().value());
    }

    @Test
    void summaryReturnsContractShapeForCompletedSession() {
        var consultation = consultation();
        consultation.recordResult("ROUTINE", "Sore throat for 1 day.",
                TriageResult.ROUTINE_ACTION, "General Practitioner");
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));

        var summary = service.summary(73L, "patient-uid");

        assertEquals("ROUTINE", summary.urgency());
        assertFalse(summary.isDiagnosis());
        assertTrue(summary.safetyNotice().contains("not a medical diagnosis"));
    }

    private PatientRecord patient() {
        return new PatientRecord("070521-10-1234", java.time.LocalDate.of(2007, 5, 21),
                "MALE", null, null);
    }

    private AiConsultation consultation() {
        var consultation = new AiConsultation(patient());
        ReflectionTestUtils.setField(consultation, "id", 73L);
        return consultation;
    }
}
