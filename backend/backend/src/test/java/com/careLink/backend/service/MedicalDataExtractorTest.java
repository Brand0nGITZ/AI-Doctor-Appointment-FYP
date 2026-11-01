package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MedicalDataExtractorTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final MedicalDataExtractor extractor = new MedicalDataExtractor(json);

    @Test
    void extractsLaboratoryValuesRangesAndFlags() throws Exception {
        String text = """
                DEMO - NOT FOR CLINICAL USE
                CareLink Medical Laboratory
                Report date: 07/09/2026
                Haemoglobin: 10.5 g/dL
                Reference range: 12.0-16.0 g/dL
                Glucose 7.1 mmol/L Reference range: 3.9-6.1 mmol/L
                """;

        var result = json.readTree(extractor.extract("Lab results", text, "{\"pages\":[]}"));

        assertEquals(2, result.path("values").size());
        assertEquals("Haemoglobin", result.path("values").get(0).path("name").asText());
        assertEquals("LOW", result.path("values").get(0).path("flag").asText());
        assertEquals("12.0-16.0", result.path("values").get(0).path("referenceRange").asText());
        assertEquals("HIGH", result.path("values").get(1).path("flag").asText());
        assertEquals(0, result.path("ocr").path("pages").size());
    }

    @Test
    void leavesNonLaboratoryReportsAsRawOcrWithoutInventingValues() throws Exception {
        var result = json.readTree(extractor.extract("Imaging", "Chest x-ray findings are clear.", "{}"));

        assertEquals(0, result.path("values").size());
        assertEquals("Imaging", result.path("category").asText());
    }
}
