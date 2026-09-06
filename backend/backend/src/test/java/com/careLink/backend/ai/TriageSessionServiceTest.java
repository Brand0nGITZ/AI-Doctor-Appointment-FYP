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

class TriageSessionServiceTest {
    private final PatientRecordRepository patients = mock(PatientRecordRepository.class);
    private final AiConsultationRepository consultations = mock(AiConsultationRepository.class);
    private final AiConsultationMessageRepository messages = mock(AiConsultationMessageRepository.class);
    private TriageSessionService service;

    @BeforeEach
    void setUp() {
        service = new TriageSessionService(patients, consultations, messages);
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
        ArgumentCaptor<AiConsultationMessage> saved = ArgumentCaptor.forClass(AiConsultationMessage.class);
        verify(messages).save(saved.capture());
        assertEquals("PATIENT", saved.getValue().getSenderType());
        assertEquals(2, saved.getValue().getSequenceNumber());
    }

    @Test
    void finalizeSessionPersistsResultAndCompletesConsultation() {
        var consultation = consultation();
        when(consultations.findByIdAndPatientAppUserFirebaseUid(73L, "patient-uid"))
                .thenReturn(Optional.of(consultation));

        service.finalizeSession(73L, "patient-uid",
                TriageResult.urgent("Headache for 2 days, moderate severity."));

        assertEquals("COMPLETED", consultation.getStatus());
        assertEquals("URGENT", consultation.getUrgencyLevel());
        assertEquals("General Practitioner", consultation.getSpecialist());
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
        return new PatientRecord("070521-10-1234", null, null, null, null);
    }

    private AiConsultation consultation() {
        var consultation = new AiConsultation(patient());
        ReflectionTestUtils.setField(consultation, "id", 73L);
        return consultation;
    }
}
