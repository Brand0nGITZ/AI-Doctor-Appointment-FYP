package com.careLink.backend.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class TriageExtractionTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void parsesCompleteExtraction() {
        var extraction = TriageExtraction.parse(TriageExtraction.parseTree(mapper, """
                {"mainSymptom":"headache","duration":"2 days","severity":"MODERATE",
                 "progression":"WORSENING","redFlagScreened":true,"redFlagReported":false,
                 "medicalContext":"none","interviewComplete":true}
                """));

        assertEquals("headache", extraction.mainSymptom());
        assertTrue(extraction.isComplete());
        assertEquals(List.of(), extraction.missingFields());
        assertEquals(6, extraction.collectedFields().size());
    }

    @Test
    void normalizesSeverityAndProgressionAliases() {
        var extraction = TriageExtraction.parse(TriageExtraction.parseTree(mapper, """
                {"mainSymptom":"cough","severity":"high","progression":"worse"}
                """));

        assertEquals("SEVERE", extraction.severity());
        assertEquals("WORSENING", extraction.progression());
    }

    @Test
    void missingFieldsListPendingInterviewItems() {
        var extraction = TriageExtraction.parse(TriageExtraction.parseTree(mapper, """
                {"mainSymptom":"cough"}
                """));

        assertEquals(
                List.of("duration", "severity", "progression", "red flags", "medical context"),
                extraction.missingFields());
        assertEquals(List.of("symptom"), extraction.collectedFields());
        assertFalse(extraction.isComplete());
    }

    @Test
    void toleratesCodeFencesAroundJson() {
        var extraction = TriageExtraction.parse(TriageExtraction.parseTree(mapper, """
                ```json
                {"mainSymptom":"rash","duration":"1 day"}
                ```
                """));

        assertEquals("rash", extraction.mainSymptom());
    }

    @Test
    void emptyReplyYieldsEmptyExtraction() {
        assertNull(TriageExtraction.parseTree(mapper, "not json at all"));
        assertNull(TriageExtraction.parseTree(mapper, ""));
        assertEquals(TriageExtraction.empty(), TriageExtraction.parse(null));
        assertTrue(TriageExtraction.parse(null).missingFields().contains("symptom"));
    }
}
