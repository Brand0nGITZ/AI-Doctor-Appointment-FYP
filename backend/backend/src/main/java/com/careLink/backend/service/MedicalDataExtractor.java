package com.careLink.backend.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Component
public class MedicalDataExtractor {
    private record LabTest(String name, String... aliases) {}

    private static final List<LabTest> LAB_TESTS = List.of(
            new LabTest("Haemoglobin", "haemoglobin", "hemoglobin", "hb"),
            new LabTest("Red blood cells", "red blood cell", "rbc"),
            new LabTest("Haematocrit", "haematocrit", "hematocrit", "hct", "pcv"),
            new LabTest("Mean corpuscular volume", "mcv", "mean corpuscular volume"),
            new LabTest("Mean corpuscular haemoglobin concentration", "mchc", "mean corpuscular haemoglobin concentration"),
            new LabTest("Mean corpuscular haemoglobin", "mch", "mean corpuscular haemoglobin"),
            new LabTest("Red cell distribution width", "rdw", "red cell distribution width"),
            new LabTest("Platelets", "platelet count", "platelets"),
            new LabTest("White blood cells", "white blood cell total", "white blood cells", "wbc"),
            new LabTest("Neutrophils", "neutrophils"),
            new LabTest("Lymphocytes", "lymphocytes"),
            new LabTest("Monocytes", "monocytes"),
            new LabTest("Eosinophils", "eosinophils"),
            new LabTest("Basophils", "basophils"),
            new LabTest("Serum iron", "serum iron"),
            new LabTest("Glucose", "glucose"),
            new LabTest("HbA1c", "hba1c", "hb a1c"),
            new LabTest("Total cholesterol", "total cholesterol"),
            new LabTest("HDL cholesterol", "hdl cholesterol", "hdl"),
            new LabTest("LDL cholesterol", "ldl cholesterol", "ldl"),
            new LabTest("Triglycerides", "triglycerides"));
    private static final Pattern CELL_VALUE = Pattern.compile(
            "^\\s*([<>]?\\d+(?:\\.\\d+)?)\\s*([a-zA-Zµμ%][a-zA-Z0-9µμ/%^.-]*)?\\s*$");
    private static final Pattern CELL_RANGE = Pattern.compile(
            "^\\s*([<>]?\\d+(?:\\.\\d+)?)\\s*[-–]\\s*([<>]?\\d+(?:\\.\\d+)?)\\s*$");
    private static final Pattern LAB_VALUE = Pattern.compile(
            "(?i)^\\s*([a-z][a-z0-9 ()'.,/-]{1,60}?)\\s*[:=]?\\s*([<>]?\\d+(?:\\.\\d+)?)"
                    + "\\s*([a-zµμ%][a-z0-9µμ/%^.-]*)?"
                    + "(?:\\s+([<>]?\\d+(?:\\.\\d+)?\\s*[-–]\\s*[<>]?\\d+(?:\\.\\d+)?))?"
                    + "(?:\\s+(high|low|normal|h|l))?\\s*$");
    private static final Pattern REFERENCE_RANGE = Pattern.compile(
            "(?i)^\\s*(?:reference|normal)\\s*(?:range)?\\s*[:=]?\\s*"
                    + "([<>]?\\d+(?:\\.\\d+)?\\s*[-–]\\s*[<>]?\\d+(?:\\.\\d+)?)"
                    + "(?:\\s*([a-zµμ%][a-z0-9µμ/%^.-]*))?.*$");
    private static final Pattern INLINE_REFERENCE_RANGE = Pattern.compile(
            "(?i)^(.*?)\\s+(?:reference|normal)\\s*(?:range)?\\s*[:=]?\\s*"
                    + "([<>]?\\d+(?:\\.\\d+)?\\s*[-–]\\s*[<>]?\\d+(?:\\.\\d+)?)"
                    + "(?:\\s*([a-zµμ%][a-z0-9µμ/%^.-]*))?\\s*$");
    private static final Pattern RANGE_NUMBERS = Pattern.compile(
            "([<>]?\\d+(?:\\.\\d+)?)\\s*[-–]\\s*([<>]?\\d+(?:\\.\\d+)?)");

    private final JsonMapper json;

    public MedicalDataExtractor(JsonMapper json) {
        this.json = json;
    }

    public String extract(String category, String text, String ocrData) {
        ObjectNode result = json.createObjectNode();
        result.put("schemaVersion", 1);
        result.put("category", category);
        ArrayNode values = result.putArray("values");
        JsonNode parsedOcr = parseOcrData(ocrData);
        if ("Lab results".equals(category)) {
            extractStructuredLabValues(parsedOcr, values);
            if (values.isEmpty()) extractLabValues(text, values);
        }
        result.set("ocr", parsedOcr);
        try {
            return json.writeValueAsString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("Extracted medical data could not be serialized.", exception);
        }
    }

    private void extractStructuredLabValues(JsonNode ocr, ArrayNode values) {
        JsonNode pages = ocr.path("pages");
        if (!pages.isArray()) return;
        for (JsonNode page : pages) {
            JsonNode rows = page.path("rows");
            if (!rows.isArray()) continue;
            for (JsonNode row : rows) extractStructuredRow(row, values);
        }
    }

    private void extractStructuredRow(JsonNode row, ArrayNode values) {
        JsonNode cells = row.path("cells");
        if (!cells.isArray()) return;
        LabTest matched = null;
        int nameIndex = -1;
        for (int index = 0; index < cells.size() && matched == null; index++) {
            String cell = normalizeName(cells.get(index).path("text").asText());
            for (LabTest test : LAB_TESTS) {
                boolean aliasMatch = java.util.Arrays.stream(test.aliases())
                        .map(this::normalizeName)
                        .anyMatch(alias -> cell.equals(alias) || cell.contains(alias));
                if (aliasMatch) {
                    matched = test;
                    nameIndex = index;
                    break;
                }
            }
        }
        if (matched == null || containsValue(values, matched.name())) return;

        Matcher valueMatch = null;
        int valueIndex = -1;
        for (int index = nameIndex + 1; index < cells.size(); index++) {
            Matcher candidate = CELL_VALUE.matcher(cells.get(index).path("text").asText());
            if (candidate.matches()) {
                valueMatch = candidate;
                valueIndex = index;
                break;
            }
        }
        if (valueMatch == null) return;

        String unit = valueMatch.group(2);
        String referenceRange = null;
        for (int index = valueIndex + 1; index < cells.size(); index++) {
            String cellText = cells.get(index).path("text").asText().trim();
            Matcher range = CELL_RANGE.matcher(cellText);
            if (range.matches()) {
                referenceRange = range.group(1) + "-" + range.group(2);
                break;
            }
            if (unit == null && cellText.matches("(?i)^[a-zµμ%][a-z0-9µμ/%^.-]*$")) unit = cellText;
        }

        ObjectNode value = values.addObject();
        value.put("name", matched.name());
        value.put("value", valueMatch.group(1));
        if (unit != null) value.put("unit", unit);
        if (referenceRange != null) value.put("referenceRange", referenceRange);
        double confidence = cells.get(valueIndex).path("confidence").asDouble(row.path("confidence").asDouble(0));
        if (confidence > 0) value.put("confidence", Math.round(confidence * 100));
        applyCalculatedFlag(value);
    }

    private boolean containsValue(ArrayNode values, String name) {
        for (JsonNode value : values) if (name.equalsIgnoreCase(value.path("name").asText())) return true;
        return false;
    }

    private String normalizeName(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private void extractLabValues(String text, ArrayNode values) {
        ObjectNode previous = null;
        for (String line : text == null ? new String[0] : text.split("\\R")) {
            String cleaned = line.replaceAll("\\s+", " ").trim();
            if (cleaned.isEmpty()) continue;

            Matcher range = REFERENCE_RANGE.matcher(cleaned);
            if (range.matches() && previous != null) {
                previous.put("referenceRange", normalizeRange(range.group(1)));
                if (!previous.hasNonNull("unit") && range.group(2) != null) previous.put("unit", range.group(2));
                applyCalculatedFlag(previous);
                continue;
            }

            Matcher inlineRange = INLINE_REFERENCE_RANGE.matcher(cleaned);
            String valueText = cleaned;
            String detectedRange = null;
            String detectedRangeUnit = null;
            if (inlineRange.matches()) {
                valueText = inlineRange.group(1).trim();
                detectedRange = inlineRange.group(2);
                detectedRangeUnit = inlineRange.group(3);
            }

            Matcher value = LAB_VALUE.matcher(valueText);
            if (!value.matches() || isHeader(value.group(1))) continue;
            previous = values.addObject();
            previous.put("name", titleCase(value.group(1).trim()));
            previous.put("value", value.group(2));
            if (value.group(3) != null) previous.put("unit", value.group(3));
            if (value.group(4) != null) previous.put("referenceRange", normalizeRange(value.group(4)));
            if (detectedRange != null) previous.put("referenceRange", normalizeRange(detectedRange));
            if (!previous.hasNonNull("unit") && detectedRangeUnit != null) previous.put("unit", detectedRangeUnit);
            if (value.group(5) != null) previous.put("flag", normalizeFlag(value.group(5)));
            else applyCalculatedFlag(previous);
        }
    }

    private JsonNode parseOcrData(String ocrData) {
        if (ocrData == null || ocrData.isBlank()) return json.createObjectNode();
        try {
            return json.readTree(ocrData);
        } catch (Exception ignored) {
            ObjectNode fallback = json.createObjectNode();
            fallback.put("raw", ocrData);
            return fallback;
        }
    }

    private void applyCalculatedFlag(ObjectNode value) {
        if (!value.hasNonNull("referenceRange")) return;
        Matcher range = RANGE_NUMBERS.matcher(value.path("referenceRange").asText());
        if (!range.matches()) return;
        try {
            BigDecimal actual = decimal(value.path("value").asText());
            BigDecimal low = decimal(range.group(1));
            BigDecimal high = decimal(range.group(2));
            value.put("flag", actual.compareTo(low) < 0 ? "LOW" : actual.compareTo(high) > 0 ? "HIGH" : "NORMAL");
        } catch (NumberFormatException ignored) {
            // Keep the value without a derived flag when OCR produced a non-numeric token.
        }
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value.replace("<", "").replace(">", ""));
    }

    private String normalizeRange(String value) {
        return value.replace('–', '-').replaceAll("\\s+", "");
    }

    private String normalizeFlag(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "h", "high" -> "HIGH";
            case "l", "low" -> "LOW";
            default -> "NORMAL";
        };
    }

    private boolean isHeader(String name) {
        String normalized = name.toLowerCase(Locale.ROOT).trim();
        return normalized.startsWith("reference") || normalized.startsWith("normal range")
                || normalized.startsWith("report date") || normalized.startsWith("date")
                || normalized.startsWith("patient") || normalized.contains("not for clinical use")
                || normalized.equals("sample") || normalized.equals("result");
    }

    private String titleCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String word : value.toLowerCase(Locale.ROOT).split(" ")) {
            if (word.isEmpty()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }
}
