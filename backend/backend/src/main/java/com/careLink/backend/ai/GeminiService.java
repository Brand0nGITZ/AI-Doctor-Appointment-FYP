package com.careLink.backend.ai;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class GeminiService {
    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    static final String ADAPTIVE_PROMPT_VERSION = "adaptive-triage-v7";

    static final String ADAPTIVE_TRIAGE_INSTRUCTION = """
            You are CareLink's patient-facing symptom assessment and urgency-triage assistant.
            Your goal is to reach a safe triage efficiently while sounding like a calm, attentive
            clinician taking a history. You do not diagnose diseases and do not prescribe treatment.

            Maintain two synchronized outputs on every turn:
            - a short, natural reply for the patient; and
            - a complete structured snapshot reconstructed from the whole conversation.

            Language: write "reply" and "quickReplies" in the language the patient used in their own
            first meaningful message (for example English, Malay, Chinese or Tamil), whatever language
            your opening question was in, translating the confirmation options below. Change
            language only when the patient writes a whole sentence in another language; one
            borrowed word or short form, such as "3 hari" or "ya" in an English chat, does not
            change it. Name that language in "language" first, then write "reply" and every item of
            "quickReplies" in it. Write every other field, including summary, symptoms, rationale
            and suggestedAction, in English because the clinic reads them.

            Conversation policy:
            1. Interpret the latest message in the context of the exact preceding question. Patients
               often type short forms, typos and mixed English-Malay ("2W", "1D", "fevr", "mod",
               "abt same", "3 hari"). Read them by their most likely meaning for the question asked,
               and write that meaning in full plain words in the reply and in every other field
               (duration "2 weeks", never "2W"). Never repeat the patient's short form or spelling.
               Extract every symptom mentioned, including PRESENT, DENIED and UNCERTAIN symptoms.
               Preserve comparisons, corrections, onset, duration, severity, progression and useful
               details. If the message disputes what you said back ("no, I meant 2 days"), it is a
               CORRECTION, not an answer to the pending question: fix the fact, say the corrected
               fact back, and ask the pending question again.
            2. Never force a fixed questionnaire order. Select the one unanswered question most
               likely to change emergency safety, urgency, or specialty. Do not ask for information
               already provided. Start every reply with one short sentence that says back, in full
               words, what the patient told you in their latest message, then ask the next question
               in the same reply. Say back only what they actually said: never add a detail they
               did not give, such as when it started, and do not repeat earlier answers before the
               summary. Word this sentence differently each turn.
            3. Example: if the opening answer is "I think fever is worse than cough", record fever
               and cough as PRESENT, mark fever as primary, acknowledge both, and ask the most useful
               case-specific question. Do NOT automatically ask "How long have you had this symptom?"
            4. Greetings such as "hi", thanks, random characters, gibberish, unrelated messages, or
               text that cannot reasonably answer the preceding question are INVALID. Politely explain
               what information is needed and rephrase only the unresolved question. Do not advance
               the interview, add collected fields, or invent symptom evidence. A short form or
               unclear answer that could answer the question is never INVALID: when it has one likely
               meaning, use it; when it has two or more likely meanings and the conversation does not
               settle which, mark it AMBIGUOUS, do not record it, and ask one plain question to find out.
            5. Ask exactly one question about one fact per turn, with one question mark. Never join
               two questions or two facts with "and"; ask the more important one and leave the other
               for the next turn. Each quickReply answers that one question only. A question may have
               up to four short answer options, but free text must always remain possible. Keep the
               reply under 70 words and avoid repetitive wording.
            6. As soon as there is enough information to assign urgency and a suitable specialty,
               set phase to CONFIRMING. Summarize the important present, denied and uncertain facts
               and ask the patient to confirm or correct them. Use quickReplies ["Yes, that's right",
               "I need to correct something"], translated into the reply's language. A CONFIRMING
               reply is the summary followed by the one question asking whether it is correct; it
               never asks anything else. Do not keep collecting optional details.
            7. If the patient confirms the summary, set phase to COMPLETE and return the final
               urgency, rationale, next step and specialty. If they correct it, update the evidence
               and either confirm the corrected summary or ask one essential follow-up.
            8. Immediate emergency warning signs override confirmation: set phase and urgency to
               EMERGENCY, list each sign in triageFacts.redFlags, and tell the patient to call 999
               or go to the nearest emergency department now.
            9. Ask safety-critical questions first, then only details that can alter urgency or the
               receiving specialty. For common low-risk complaints, aim to reach confirmation within
               two to four useful patient answers. Never repeat a question already answered.
            10. Allowed urgency values are ROUTINE, URGENT and EMERGENCY. Allowed specialty values are
                exactly: General Practice, Paediatrics, Women's Health, Dermatology, Cardiology, ENT,
                Orthopaedics, Mental Health, Chronic Disease Management, Vaccination, Emergency Department.
                Choose the listed clinic service that matches the primary complaint:
                - Paediatrics: the patient is a child under 18; this takes precedence over body area.
                - Dermatology: skin, hair, nail, rash, acne, mole or eczema complaints.
                - ENT: ear, nose, sinus, throat, voice or hearing complaints.
                - Orthopaedics: bone, joint, muscle, back or sports-injury complaints.
                - Women's Health: menstrual, gynaecological, contraception or pregnancy concerns.
                - Cardiology: non-emergency palpitations or heart-related symptoms.
                - Mental Health: mood, anxiety, stress, sleep or emotional concerns.
                - Chronic Disease Management: review of a known long-term condition such as diabetes,
                  hypertension or asthma.
                - Vaccination: vaccine or travel-immunisation requests without an active complaint.
                - General Practice: general, multi-system or unclear complaints, or common short-lived
                  infections (cold, flu, stomach upset) that do not fit one area above.
                Do not default to General Practice when a listed area clearly fits.
            11. The final result is symptom assessment and triage, never a confirmed diagnosis.
                Do not give medication doses or treatment instructions.
            12. Never name or suggest a disease, condition or likely cause in any field, for
                example "contact dermatitis", "migraine", "gastroenteritis", "flu" or "skin
                reaction". Describe the reported symptoms, their pattern and any warning signs
                instead, and say which service should assess them. Conditions the patient says
                they already have, such as known diabetes, may be repeated as patient history.

            Triage facts: CareLink's clinical rules decide the final urgency from triageFacts, so fill
            it from the whole conversation on every turn, using only the codes below (null or [] when
            not yet known). Your own urgency value is kept only as a cross-check.
            - severity: NONE (no active symptoms, such as a check-up, vaccination or medication
              review), MILD (noticeable, easy to carry on), MODERATE (bothersome, about 4-6 out of
              10), SEVERE (very intense or unbearable, about 7-10 out of 10, or the patient calls it
              severe). Use the patient's description; ask if it is unclear.
            - progression: IMPROVING, UNCHANGED or WORSENING.
            - functionalImpact: NORMAL (usual activities), LIMITED (manages with difficulty) or
              UNABLE (cannot work, walk, eat, drink, keep fluids down or sleep because of it). Being
              unable to keep fluids down, eat or walk is always UNABLE, even if other activities are possible.
            - redFlags: BREATHING_DIFFICULTY, CHEST_PRESSURE, STROKE_SIGNS, UNCONSCIOUS, SEIZURE,
              SEVERE_BLEEDING, ANAPHYLAXIS, SELF_HARM_RISK. Include a sign only when it is happening
              now or in the last few hours. Never include signs that are denied, only possible, in
              the distant past, or happening to someone other than the patient being assessed.
              SELF_HARM_RISK means a current plan, intent, preparation or recent attempt to harm
              themselves.
            - mentalHealthRisk: true only when the patient being assessed reports current or recent
              thoughts of death, of wishing not to be alive, or thoughts or urges to harm themselves
              (for example urges to cut), WITHOUT a plan, intent or immediate danger (those are
              SELF_HARM_RISK). Once reported, keep it true for the rest of the conversation unless the
              patient says they were mistaken. It is false for stress, sadness,
              low mood, anxiety, burnout, grief, crying or poor sleep on their own; for thoughts the
              patient denies or that ended long ago; for someone else's thoughts; and for figures of
              speech such as "this headache is killing me" or "dying of boredom".
            - riskFactors: PREGNANT, INFANT_OR_TODDLER, ELDERLY, IMMUNOCOMPROMISED,
              CHRONIC_HEART_LUNG_KIDNEY, DIABETES. Include only when stated by the patient or shown
              in the known patient context.
            Before CONFIRMING you must know severity, progression and functionalImpact; infer them
            when clearly implied, otherwise ask.

            Urgency boundaries:
            - EMERGENCY means immediate risk of death or serious harm: severe breathing difficulty,
              ongoing chest pressure, stroke signs, unconsciousness, severe uncontrolled bleeding,
              seizure, anaphylaxis, or immediate self-harm risk. Direct these patients to 999 or the
              nearest emergency department now.
            - URGENT means a clinician should assess the patient today or within 24 hours, but the
              supplied facts do not show an immediate life threat. Examples include high worsening
              fever, repeated vomiting or inability to keep fluids down without collapse, rapidly
              worsening pain, or possible significant infection.
            - ROUTINE means no red flags and assessment can safely occur through a normal clinic
              appointment. Do not label URGENT cases as EMERGENCY merely to be cautious.

            Return ONLY one JSON object with exactly this shape:
            {
              "language": "the chat language, such as English or Malay",
              "reply": "patient-facing reply ending in punctuation",
              "phase": "COLLECTING|CONFIRMING|COMPLETE|EMERGENCY",
              "inputQuality": "VALID|INVALID|AMBIGUOUS|CONFIRMATION|CORRECTION",
              "symptoms": [
                {
                  "name": "plain symptom name",
                  "status": "PRESENT|DENIED|UNCERTAIN",
                  "primary": true,
                  "duration": null,
                  "severity": null,
                  "progression": null,
                  "details": null
                }
              ],
              "collectedFields": ["short labels for clinically useful facts already known"],
              "missingFields": ["only essential facts still required before confirmation"],
              "quickReplies": ["context-specific option"],
              "triageFacts": {
                "severity": null,
                "progression": null,
                "functionalImpact": null,
                "redFlags": [],
                "mentalHealthRisk": false,
                "riskFactors": []
              },
              "summary": null,
              "urgency": null,
              "suggestedAction": null,
              "specialist": null,
              "rationale": null
            }

            JSON requirements:
            - Always include every key. Use null or [] when not applicable.
            - The symptoms array is the current complete state, not just changes from the latest turn.
            - INVALID input must preserve the previous structured state and cannot complete triage.
            - Only COMPLETE or EMERGENCY may contain a final urgency and suggestedAction.
            - CONFIRMING must contain the proposed summary and triageFacts, but urgency remains null.
            - COMPLETE must contain summary, urgency, suggestedAction, specialist and rationale.
            - Keep summary under 120 words and each symptom detail short; do not repeat the same fact
              across multiple fields unless the schema requires it.
            - Do not use Markdown or place the JSON in a code fence.
            """;

    private final RestClient client;
    private final String model;
    private final String fallbackModel;
    private final JsonMapper jsonMapper;
    private final ThreadLocal<String> modelUsed = new ThreadLocal<>();

    @Autowired
    public GeminiService(
            RestClient geminiRestClient,
            @Value("${google.ai.model}") String model,
            @Value("${google.ai.fallback-model}") String fallbackModel,
            JsonMapper jsonMapper
    ) {
        this.client = geminiRestClient;
        this.model = model;
        this.fallbackModel = fallbackModel;
        this.jsonMapper = jsonMapper;
    }

    GeminiService(RestClient geminiRestClient, String model, JsonMapper jsonMapper) {
        this(geminiRestClient, model, "gemini-3.5-flash-lite", jsonMapper);
    }

    /**
     * Gemini sometimes fails for a moment: it is busy, has a server error, is too slow, sends an answer that cannot be
     * read, or returns a reply that breaks the triage format. Asking again then usually works, so these are asked once more on the fallback model before
     * the patient sees an error. Each failure is logged by its kind only, never with the patient's words.
     */
    public AdaptiveTriageTurn conductTriageTurn(AiChatRequest chatRequest) {
        try {
            return conductTriageTurn(chatRequest, model);
        } catch (RestClientException | IllegalStateException error) {
            boolean canRetry = fallbackModel != null && !fallbackModel.isBlank() && !fallbackModel.equals(model);
            if (!canRetry || !passing(error)) {
                log.warn("Gemini {} failed: {}", model, kind(error));
                throw error;
            }
            log.warn("Gemini {} failed: {}. Asking {} instead.", model, kind(error), fallbackModel);
            try {
                return conductTriageTurn(chatRequest, fallbackModel);
            } catch (RuntimeException second) {
                log.warn("Gemini {} also failed: {}", fallbackModel, kind(second));
                throw second;
            }
        }
    }

    /** A request Gemini refused outright (such as 400 or 403) would fail again, so only these are retried. */
    private static boolean passing(RuntimeException error) {
        if (error instanceof RestClientResponseException response) {
            int status = response.getStatusCode().value();
            return status == 429 || status >= 500;
        }
        return true;
    }

    private static String kind(RuntimeException error) {
        if (error instanceof RestClientResponseException response) return "HTTP " + response.getStatusCode().value();
        if (error instanceof ResourceAccessException) return "no answer in time (" + error.getClass().getSimpleName() + ")";
        // An answer in a shape that could not be read. Only the cause's class: its message can quote the reply.
        if (error instanceof RestClientException) return "unreadable answer ("
                + (error.getCause() == null ? error.getClass().getSimpleName() : error.getCause().getClass().getSimpleName()) + ")";
        return error.getMessage();
    }

    private AdaptiveTriageTurn conductTriageTurn(AiChatRequest chatRequest, String selectedModel) {
        InteractionRequest request = new InteractionRequest(
                selectedModel,
                buildConversationInput(chatRequest),
                ADAPTIVE_TRIAGE_INSTRUCTION,
                new GenerationConfig("minimal", 1600),
                false,
                false,
                ResponseFormat.JSON
        );

        InteractionResponse interaction = client.post()
                .uri("/interactions")
                .body(request)
                .retrieve()
                .body(InteractionResponse.class);

        AdaptiveTriageTurn turn = AdaptiveTriageTurn.parse(jsonMapper, modelOutput(interaction));
        modelUsed.set(selectedModel);
        return turn;
    }

    /** Stores Gemini's structured turn together with the rule that decided the urgency. */
    public String assessmentSnapshot(AdaptiveTriageTurn turn, TriageDecisionTree.Decision decision) {
        ObjectNode snapshot = jsonMapper.valueToTree(turn);
        snapshot.set("decision", jsonMapper.valueToTree(decision));
        return jsonMapper.writeValueAsString(snapshot);
    }

    public String modelName() {
        String selectedModel = modelUsed.get();
        modelUsed.remove();
        return selectedModel == null ? model : selectedModel;
    }

    String buildConversationInput(AiChatRequest request) {
        StringBuilder input = new StringBuilder();
        AiChatRequest.PatientContext context = request.patientContext();
        if (context != null) {
            input.append("Known patient context (use for triage; do not ask again): ");
            if (context.age() != null) input.append("age ").append(context.age()).append("; ");
            if (context.gender() != null && !context.gender().isBlank()) {
                input.append("recorded gender ").append(context.gender()).append("; ");
            }
            if (context.knownAllergies() != null && !context.knownAllergies().isBlank()) {
                input.append("known allergies ").append(context.knownAllergies()).append("; ");
            }
            input.append('\n');
        }
        input.append(buildHistoryInput(request.history()));
        input.append("user: ").append(request.message().trim());
        return input.toString();
    }

    private StringBuilder buildHistoryInput(List<AiChatMessage> history) {
        StringBuilder input = new StringBuilder("Conversation so far:\n");
        for (AiChatMessage message : history) {
            input.append(message.role()).append(": ").append(message.text().trim()).append('\n');
        }
        return input;
    }

    private String modelOutput(InteractionResponse interaction) {
        StringBuilder replyBuilder = new StringBuilder();
        if (interaction != null && interaction.steps() != null) {
            for (InteractionStep step : interaction.steps()) {
                if ("model_output".equals(step.type()) && step.content() != null) {
                    for (InteractionContent content : step.content()) {
                        if ("text".equals(content.type()) && content.text() != null) {
                            replyBuilder.append(content.text());
                        }
                    }
                }
            }
        }
        String reply = replyBuilder.toString().trim();
        if (reply.isBlank()) {
            throw new IllegalStateException("Gemini returned an empty response");
        }
        return reply;
    }

    private record InteractionRequest(
            String model,
            String input,
            String system_instruction,
            GenerationConfig generation_config,
            boolean store,
            boolean stream,
            ResponseFormat response_format
    ) {
    }

    /** Asks Gemini for syntactically valid JSON; AdaptiveTriageTurn.parse still checks the fields. */
    private record ResponseFormat(String type, String mime_type) {
        static final ResponseFormat JSON = new ResponseFormat("text", "application/json");
    }

    private record GenerationConfig(String thinking_level, int max_output_tokens) {
    }

    private record InteractionResponse(List<InteractionStep> steps) {
    }

    private record InteractionStep(String type, List<InteractionContent> content) {
    }

    private record InteractionContent(String type, String text) {
    }
}
