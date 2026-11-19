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

    @Test
    void mapsOcrTableRowsIntoNamedIndicators() throws Exception {
        String structured = """
                {"pages":[{"rows":[
                  {"text":"1 Haemoglobin (Hb) 15.1 g/dL 11.5-16.0","confidence":0.96,"cells":[
                    {"text":"1","confidence":0.99},{"text":"Haemoglobin (Hb)","confidence":0.98},
                    {"text":"15.1","confidence":0.96},{"text":"g/dL","confidence":0.95},{"text":"11.5-16.0","confidence":0.94}]},
                  {"text":"9 White Blood Cell, Total 6.9 tho/cumm 4.0-11.0","confidence":0.93,"cells":[
                    {"text":"9","confidence":0.99},{"text":"White Blood Cell, Total","confidence":0.94},
                    {"text":"6.9","confidence":0.93},{"text":"tho/cumm","confidence":0.90},{"text":"4.0-11.0","confidence":0.92}]}
                ]}]}
                """;

        var result = json.readTree(extractor.extract("Lab results", "", structured));

        assertEquals(2, result.path("values").size());
        assertEquals("Haemoglobin", result.path("values").get(0).path("name").asText());
        assertEquals("15.1", result.path("values").get(0).path("value").asText());
        assertEquals("g/dL", result.path("values").get(0).path("unit").asText());
        assertEquals("NORMAL", result.path("values").get(0).path("flag").asText());
        assertEquals(96, result.path("values").get(0).path("confidence").asInt());
        assertEquals("White blood cells", result.path("values").get(1).path("name").asText());
    }

    /** Builds a row from {text, left, confidence} cells laid out like a photographed bilingual report. */
    private String row(Object... cells) {
        StringBuilder result = new StringBuilder("{\"text\":\"row\",\"confidence\":0.9,\"cells\":[");
        for (int index = 0; index < cells.length; index += 3) {
            double left = ((Number) cells[index + 1]).doubleValue();
            if (index > 0) result.append(',');
            result.append("{\"text\":\"").append(cells[index]).append("\",\"confidence\":")
                    .append(cells[index + 2]).append(",\"box\":[").append(left).append(",0,")
                    .append(left + 30).append(",10]}");
        }
        return result.append("]}").toString();
    }

    private tools.jackson.databind.JsonNode extractTable(String... rows) throws Exception {
        String header = row("No. Description", 150, 1.0, "Result", 470, 1.0, "Unit", 590, 1.0, "Reference Value", 680, 1.0);
        String structured = "{\"pages\":[{\"rows\":[" + header + "," + String.join(",", rows) + "]}]}";
        return json.readTree(extractor.extract("Lab results", "", structured)).path("values");
    }

    private tools.jackson.databind.JsonNode named(tools.jackson.databind.JsonNode values, String name) {
        for (var value : values) if (name.equals(value.path("name").asText())) return value;
        return null;
    }

    @Test
    void aFlagColumnDoesNotHideTheReferenceRange() throws Exception {
        var values = extractTable(
                row("Glucose", 150, 1.0, "6.4", 470, 1.0, "mmol/L", 590, 1.0, "3.9-6.1", 680, 1.0, "H", 800, 1.0),
                row("Triglycerides", 150, 1.0, "2.1", 470, 1.0, "mmol/L", 590, 1.0, "<1.7", 680, 1.0, "High", 800, 1.0),
                row("Haemoglobin", 150, 1.0, "11.2", 470, 1.0, "L", 530, 1.0, "g/dL", 590, 1.0, "13.0-17.0", 680, 1.0),
                row("Platelets", 150, 1.0, "265", 470, 1.0, "x10^9/L", 590, 1.0, "150-410", 680, 1.0));

        assertEquals("3.9-6.1", named(values, "Glucose").path("referenceRange").asText());
        assertEquals("HIGH", named(values, "Glucose").path("flag").asText());
        assertEquals("<1.7", named(values, "Triglycerides").path("referenceRange").asText());
        assertEquals("HIGH", named(values, "Triglycerides").path("flag").asText());
        assertEquals("g/dL", named(values, "Haemoglobin").path("unit").asText(), "a flag beside the result is not the unit");
        assertEquals("LOW", named(values, "Haemoglobin").path("flag").asText());
        assertEquals("NORMAL", named(values, "Platelets").path("flag").asText());
    }

    @Test
    void readsAnyTestPrintedInATableIncludingOneSidedRanges() throws Exception {
        var values = extractTable(
                row("19 Urea", 150, 1.0, "RA", 330, 0.52, "4.2", 470, 0.99, "mmol/L", 590, 1.0, "2.8-7.2", 680, 1.0),
                row("39", 145, 1.0, "AST (SGOT)", 170, 0.98, "44", 320, 0.43, "21", 470, 1.0, "U/L", 590, 1.0, "<35", 680, 1.0),
                row("42 Cholesterol, Total", 145, 0.98, "-5.82", 470, 0.96, "↑ mmol/L", 570, 0.92, "<5.20", 680, 1.0),
                row("43", 145, 1.0, "HDL-Chol. (good)", 170, 0.99, "1.99", 470, 1.0, "mmol/L", 590, 1.0, ">1.03", 680, 1.0),
                row("21", 150, 1.0, "estimated GFR-cr (MDRD)", 175, 1.0, "94", 470, 1.0, "ml/min/1.73m2 > 60", 590, 0.98));

        assertEquals(5, values.size());
        assertEquals("4.2", named(values, "Urea").path("value").asText());
        assertEquals("21", named(values, "AST (SGOT)").path("value").asText(), "text in the name column is not a result");
        assertEquals("NORMAL", named(values, "AST (SGOT)").path("flag").asText());
        assertEquals("5.82", named(values, "Total cholesterol").path("value").asText());
        assertEquals("mmol/L", named(values, "Total cholesterol").path("unit").asText());
        assertEquals("HIGH", named(values, "Total cholesterol").path("flag").asText());
        assertEquals("NORMAL", named(values, "HDL cholesterol").path("flag").asText());
        assertEquals("ml/min/1.73m2", named(values, "estimated GFR-cr (MDRD)").path("unit").asText());
        assertEquals(">60", named(values, "estimated GFR-cr (MDRD)").path("referenceRange").asText());
    }

    @Test
    void doesNotConfuseRelatedTestsWithAKnownTest() throws Exception {
        var values = extractTable(
                row("50 Glycated Hb (HbA1c)", 150, 0.95, "5.6", 470, 1.0, "%", 590, 1.0),
                row("44", 145, 1.0, "Non-HDL-Chol. (bad)", 170, 1.0, "3.83", 470, 0.95, "mmol/L", 590, 1.0, "<3.37", 680, 1.0),
                row("47", 145, 1.0, "Total/HDL-Chol Ratio", 170, 0.98, "2.90", 470, 1.0, "index", 590, 1.0),
                row("31", 145, 1.0, "Urine Creatinine", 170, 1.0, "2.2", 470, 1.0, "mmol/L", 590, 1.0));

        assertEquals(4, values.size());
        assertEquals("5.6", named(values, "HbA1c").path("value").asText());
        assertEquals("HIGH", named(values, "Non-HDL-Chol.").path("flag").asText());
        assertEquals("2.90", named(values, "Total/HDL-Chol Ratio").path("value").asText());
        assertEquals("2.2", named(values, "Urine Creatinine").path("value").asText());
    }

    @Test
    void neverTurnsLegendsOrDiagnosticGuidanceIntoResults() throws Exception {
        var values = extractTable(
                row("15", 175, 1.0, "Kidney Failure", 240, 0.99, "<15", 380, 1.0),
                row("49", 135, 1.0, "Glucose", 155, 1.0, "5.6", 470, 1.0, "mmol/L", 590, 0.95,
                        "Normal: <6.1, Impaired: 6.1-6.9.", 680, 0.97),
                row("Printed: 03/10/2023, 20:00", 480, 0.96));

        assertEquals(1, values.size());
        var glucose = named(values, "Glucose");
        assertEquals("5.6", glucose.path("value").asText());
        assertEquals(false, glucose.has("referenceRange"));
        assertEquals(false, glucose.has("flag"));
    }

    @Test
    void keepsQualitativeResultsWithoutAFlagAndJoinsWrappedNames() throws Exception {
        var values = extractTable(
                row("53", 135, 1.0, "Hep. Bs Ag", 157, 0.98, "Non-Reactive", 470, 0.61, "Non-Reactive", 680, 0.99),
                row("52", 137, 1.0, "VDRL (RPR/TRUST)", 157, 0.98, "n.a", 470, 1.0),
                row("60", 111, 1.0, "Carcino-Embryonic Ag", 146, 1.0, "0.6", 470, 0.96, "ng/ml", 590, 1.0),
                row("(CEA)", 145, 1.0),
                row("TUMOUR MARKERS", 124, 0.96));

        assertEquals(2, values.size());
        assertEquals("Non-Reactive", named(values, "Hep. Bs Ag").path("value").asText());
        assertEquals(61, named(values, "Hep. Bs Ag").path("confidence").asInt());
        assertEquals(false, named(values, "Hep. Bs Ag").has("flag"));
        assertEquals("0.6", named(values, "Carcino-Embryonic Ag (CEA)").path("value").asText());
    }

    @Test
    void aTestWhoseResultIsUnreadableIsNotJoinedToThePreviousName() throws Exception {
        var values = extractTable(
                row("44", 145, 1.0, "Non-HDL-Chol. (bad)", 170, 1.0, "3.83", 470, 0.95, "mmol/L", 590, 1.0),
                row("45", 145, 1.0, "LDL-Chol. (bad)", 170, 0.98, "↑ mmol/L", 570, 0.9, "<2.60", 680, 1.0),
                row("47", 145, 1.0, "Triglycerides", 170, 1.0, "0.83", 470, 1.0, "mmol/L", 590, 1.0),
                row("48 Free Text", 145, 1.0));

        assertEquals(2, values.size());
        assertEquals("3.83", named(values, "Non-HDL-Chol.").path("value").asText());
        assertEquals("0.83", named(values, "Triglycerides").path("value").asText());
    }

    @Test
    void keepsAZeroConfidenceSoTheValueRemainsEditable() throws Exception {
        var values = extractTable(row("Urea", 150, 1.0, "4.2", 470, 0.0, "mmol/L", 590, 1.0));

        assertEquals(0, values.get(0).path("confidence").asInt(100));
    }
}
