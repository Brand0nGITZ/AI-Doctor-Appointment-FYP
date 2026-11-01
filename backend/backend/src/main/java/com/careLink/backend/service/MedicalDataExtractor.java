package com.careLink.backend.service;

import java.math.BigDecimal;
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
        if ("Lab results".equals(category)) extractLabValues(text, values);
        result.set("ocr", parseOcrData(ocrData));
        try {
            return json.writeValueAsString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("Extracted medical data could not be serialized.", exception);
        }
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
