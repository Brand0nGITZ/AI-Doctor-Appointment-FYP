package com.careLink.backend.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    /** Left edges of a printed results table. A missing column is treated as starting further right. */
    private record TableColumns(double result, double unit, double reference) {}

    /** Gives common tests one name, so reports from different laboratories can be compared. */
    private static final List<LabTest> LAB_TESTS = List.of(
            new LabTest("Haemoglobin", "haemoglobin", "hemoglobin", "hb"),
            new LabTest("Red blood cells", "red blood cell", "red blood cells", "rbc"),
            new LabTest("Haematocrit", "haematocrit", "hematocrit", "hct", "pcv"),
            new LabTest("Mean corpuscular volume", "mcv", "mean corpuscular volume"),
            new LabTest("Mean corpuscular haemoglobin concentration", "mchc", "mean corpuscular haemoglobin concentration"),
            new LabTest("Mean corpuscular haemoglobin", "mch", "mean corpuscular haemoglobin"),
            new LabTest("Red cell distribution width", "rdw", "red cell distribution width"),
            new LabTest("Platelets", "platelet", "platelet count", "platelets"),
            new LabTest("White blood cells", "white blood cell", "white blood cell total", "white blood cells", "wbc"),
            new LabTest("Neutrophils", "neutrophils"),
            new LabTest("Lymphocytes", "lymphocytes"),
            new LabTest("Monocytes", "monocytes"),
            new LabTest("Eosinophils", "eosinophils"),
            new LabTest("Basophils", "basophils"),
            new LabTest("Serum iron", "serum iron"),
            new LabTest("Glucose", "glucose"),
            new LabTest("HbA1c", "hba1c", "hb a1c", "glycated hb", "glycated haemoglobin", "glycated hemoglobin"),
            new LabTest("Total cholesterol", "total cholesterol", "cholesterol total", "cholesterol"),
            new LabTest("HDL cholesterol", "hdl cholesterol", "hdl chol", "hdl"),
            new LabTest("LDL cholesterol", "ldl cholesterol", "ldl chol", "ldl"),
            new LabTest("Triglycerides", "triglycerides"));
    /** Words that make a row a different test from the one its other words name, e.g. Non-HDL or Urine Creatinine. */
    private static final Set<String> DIFFERENT_TEST_WORDS = Set.of("non", "ratio", "urine", "corrected");
    private static final Set<String> QUALITATIVE_WORDS = Set.of(
            "reactive", "non", "nonreactive", "positive", "negative", "nil", "trace", "detected", "not", "absent",
            "present", "yellow", "amber", "straw", "pale", "clear", "cloudy", "slightly", "turbid");
    private static final String NUMBER = "\\d[\\d,]*(?:\\.\\d+)?";
    private static final String UNIT = "[a-zA-Zµμ%][a-zA-Z0-9µμ/%^.-]*";
    /** Pen marks and highlighter on a photographed report can read as leading dashes or a trailing asterisk. */
    private static final Pattern CELL_VALUE = Pattern.compile(
            "^[\\s\\-–—_~→.]*([<>]?)\\s*(" + NUMBER + ")[*#]*\\s*(" + UNIT + ")?\\s*$");
    private static final Pattern NUMERIC_RANGE = Pattern.compile(
            "^([<>]?\\s*" + NUMBER + ")\\s*[-–—]\\s*([<>]?\\s*" + NUMBER + ")$");
    private static final Pattern NUMERIC_BOUND = Pattern.compile("^([<>≤≥])\\s*(" + NUMBER + ")$");
    private static final Pattern UNIT_WITH_REFERENCE = Pattern.compile(
            "^(" + UNIT + ")\\s+((?:[<>≤≥]\\s*)?" + NUMBER + "(?:\\s*[-–—]\\s*" + NUMBER + ")?)$");
    /** An up/down arrow beside the unit is often recognised as a stray character. */
    private static final Pattern UNIT_ARROW = Pattern.compile("^(?:[↑↓^]|[1tTlI|])\\s+");
    private static final Pattern LEADING_ROW_NUMBER = Pattern.compile("^[^\\p{L}(]*(?:\\d+\\s+)?");
    /**
     * A laboratory's own high/low mark printed in a separate cell, e.g. "H" in a Flag column. It is not part of
     * the unit or reference range; the flag is worked out again from the value and the range.
     */
    private static final Pattern FLAG_MARK = Pattern.compile("^(?:[HL]{1,2}|[Hh]igh|HIGH|[Ll]ow|LOW|[*↑↓]+)$");
    private static final double COLUMN_TOLERANCE = 40;
    private static final double CONTINUATION_TOLERANCE = 12;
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
            if (values.isEmpty()) extractLabValues(text, parsedOcr, values);
        }
        result.set("ocr", parsedOcr);
        try {
            return json.writeValueAsString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("Extracted medical data could not be serialized.", exception);
        }
    }

    /** Every text cell in reading order, for finding metadata that OCR rows may merge with other columns. */
    public List<String> cellTexts(String ocrData) {
        List<String> texts = new ArrayList<>();
        for (JsonNode page : parseOcrData(ocrData).path("pages"))
            for (JsonNode row : page.path("rows"))
                for (JsonNode cell : row.path("cells")) texts.add(cell.path("text").asText());
        return texts;
    }

    private void extractStructuredLabValues(JsonNode ocr, ArrayNode values) {
        JsonNode pages = ocr.path("pages");
        if (!pages.isArray()) return;
        for (JsonNode page : pages) {
            JsonNode rows = page.path("rows");
            if (!rows.isArray()) continue;
            boolean hasTableHeader = false;
            for (JsonNode row : rows) hasTableHeader |= tableColumns(row.path("cells")) != null;
            if (hasTableHeader) extractTableRows(rows, values);
            else for (JsonNode row : rows) extractNamedRow(row, values);
        }
    }

    private TableColumns tableColumns(JsonNode cells) {
        Double result = null, unit = null, reference = null;
        for (JsonNode cell : cells) {
            if (!cell.path("box").isArray()) continue;
            String text = cell.path("text").asText().trim().toLowerCase(Locale.ROOT);
            double left = cell.path("box").get(0).asDouble();
            if (text.matches("results?")) result = left;
            else if (text.matches("units?")) unit = left;
            else if (text.startsWith("reference") || text.startsWith("normal range") || text.startsWith("ref."))
                reference = left;
        }
        if (result == null || (unit == null && reference == null)) return null;
        double referenceLeft = reference == null ? Double.MAX_VALUE : reference;
        return new TableColumns(result, unit == null ? referenceLeft : unit, referenceLeft);
    }

    /**
     * Reads rows by the columns of the table header, so any printed test can be extracted. Text outside
     * those columns is ignored: a bilingual name column or a legend table never supplies a result.
     */
    private void extractTableRows(JsonNode rows, ArrayNode values) {
        TableColumns columns = null;
        ObjectNode previous = null;
        double previousNameLeft = 0;
        for (JsonNode row : rows) {
            JsonNode cells = row.path("cells");
            TableColumns header = tableColumns(cells);
            if (header != null) {
                columns = header;
                previous = null;
                continue;
            }
            if (columns == null || !cells.isArray()) continue;

            String name = null, unit = null;
            double nameLeft = 0;
            String[] value = null;
            JsonNode valueCell = null;
            StringBuilder reference = new StringBuilder();
            for (JsonNode cell : cells) {
                JsonNode box = cell.path("box");
                if (!box.isArray()) continue;
                String text = cell.path("text").asText().trim();
                double center = (box.get(0).asDouble() + box.get(2).asDouble()) / 2;
                if (center >= columns.result() - COLUMN_TOLERANCE && FLAG_MARK.matcher(text).matches()) continue;
                if (center < columns.result() - COLUMN_TOLERANCE) {
                    if (name == null && text.replaceAll("[^\\p{L}]", "").length() >= 2) {
                        name = cleanTestName(text);
                        nameLeft = box.get(0).asDouble();
                    }
                } else if (center < columns.unit() - 10) {
                    if (value == null) {
                        value = parseResult(text);
                        if (value != null) valueCell = cell;
                    }
                } else if (center < columns.reference() - 15) {
                    Matcher merged = UNIT_WITH_REFERENCE.matcher(UNIT_ARROW.matcher(text).replaceFirst(""));
                    if (merged.matches()) {
                        unit = merged.group(1);
                        reference.append(merged.group(2));
                    } else if (unit == null) {
                        unit = cleanUnit(text);
                    }
                } else {
                    if (!reference.isEmpty()) reference.append(' ');
                    reference.append(text);
                }
            }

            // A row with its own number or unit is a separate test whose result could not be read.
            boolean ownTestRow = unit != null || hasRowNumber(cells);
            if (name != null && value == null && previous != null && !ownTestRow
                    && isNameContinuation(name, nameLeft, previousNameLeft)) {
                String joined = previous.path("name").asText() + " " + name;
                if (canonicalName(joined) == null) previous.put("name", truncateName(joined));
                previous = null;
                continue;
            }
            previous = null;
            if (name == null || value == null) continue;
            if (value[1] != null && unit == null) unit = value[1];
            ObjectNode added = addValue(values, Objects.requireNonNullElse(canonicalName(name), name), value[0], unit,
                    normalizeReference(reference.toString()), valueCell, row);
            if (added != null) {
                previous = added;
                previousNameLeft = nameLeft;
            }
        }
    }

    /** Pages without a recognisable table header only accept tests with a known name. */
    private void extractNamedRow(JsonNode row, ArrayNode values) {
        JsonNode cells = row.path("cells");
        if (!cells.isArray()) return;
        String matched = null;
        int nameIndex = -1;
        for (int index = 0; index < cells.size() && matched == null; index++) {
            matched = canonicalName(cells.get(index).path("text").asText());
            nameIndex = index;
        }
        if (matched == null) return;

        String[] value = null;
        int valueIndex = -1;
        for (int index = nameIndex + 1; index < cells.size() && value == null; index++) {
            value = parseResult(cells.get(index).path("text").asText());
            valueIndex = index;
        }
        if (value == null) return;

        String unit = value[1];
        String referenceRange = null;
        for (int index = valueIndex + 1; index < cells.size() && referenceRange == null; index++) {
            String cellText = cells.get(index).path("text").asText().trim();
            if (FLAG_MARK.matcher(cellText).matches()) continue;
            referenceRange = normalizeReference(cellText);
            if (referenceRange == null && unit == null) unit = cleanUnit(cellText);
        }
        addValue(values, matched, value[0], unit, referenceRange, cells.get(valueIndex), row);
    }

    private ObjectNode addValue(ArrayNode values, String name, String result, String unit, String referenceRange,
            JsonNode valueCell, JsonNode row) {
        if (containsValue(values, name)) return null;
        ObjectNode value = values.addObject();
        value.put("name", name);
        value.put("value", result);
        if (unit != null) value.put("unit", unit);
        if (referenceRange != null) value.put("referenceRange", referenceRange);
        JsonNode confidence = valueCell.has("confidence") ? valueCell.path("confidence") : row.path("confidence");
        if (confidence.isNumber()) value.put("confidence", Math.round(confidence.asDouble() * 100));
        applyCalculatedFlag(value);
        return value;
    }

    /** Returns {value, unit printed in the same cell}, or null when the text is not a laboratory result. */
    private boolean hasRowNumber(JsonNode cells) {
        return !cells.isEmpty() && cells.get(0).path("text").asText().trim().matches("^[^\\p{L}]*\\d+.*");
    }

    private String[] parseResult(String text) {
        Matcher numeric = CELL_VALUE.matcher(text);
        if (numeric.matches()) return new String[] {numeric.group(1) + numeric.group(2).replace(",", ""), numeric.group(3)};
        return isQualitativeResult(text) ? new String[] {text.trim(), null} : null;
    }

    private boolean isQualitativeResult(String text) {
        String[] words = text.trim().toLowerCase(Locale.ROOT).split("[\\s-]+");
        return !text.isBlank() && Arrays.stream(words).allMatch(QUALITATIVE_WORDS::contains);
    }

    /** Only plain numeric limits are kept. Labelled guidance such as disease-stage cut-offs is not a usable range. */
    private String normalizeReference(String text) {
        String cleaned = text.trim();
        if (cleaned.isEmpty()) return null;
        Matcher range = NUMERIC_RANGE.matcher(cleaned);
        if (range.matches())
            return range.group(1).replaceAll("\\s+", "") + "-" + range.group(2).replaceAll("\\s+", "");
        Matcher bound = NUMERIC_BOUND.matcher(cleaned);
        if (bound.matches()) return bound.group(1) + bound.group(2);
        return isQualitativeResult(cleaned) ? cleaned : null;
    }

    private String cleanUnit(String text) {
        String unit = UNIT_ARROW.matcher(text.trim()).replaceFirst("");
        return unit.matches(UNIT) ? unit : null;
    }

    private String cleanTestName(String text) {
        String name = LEADING_ROW_NUMBER.matcher(text.trim()).replaceFirst("");
        name = name.replaceAll("(?i)\\s*\\((?:good|bad)\\)\\s*$", "").replaceAll("\\s+", " ").trim();
        return truncateName(name);
    }

    private String truncateName(String name) {
        return name.substring(0, Math.min(name.length(), 100));
    }

    /** A wrapped test name sits under the previous name; section titles are capitals and notes are long. */
    private boolean isNameContinuation(String text, double left, double previousLeft) {
        return Math.abs(left - previousLeft) <= CONTINUATION_TOLERANCE && text.length() <= 20
                && (text.startsWith("(") || !text.equals(text.toUpperCase(Locale.ROOT)));
    }

    /** Matches whole words, preferring the longest alias: "Glycated Hb" must not become Haemoglobin. */
    private String canonicalName(String printed) {
        List<String> words = List.of(printed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim().split(" "));
        if (words.stream().anyMatch(DIFFERENT_TEST_WORDS::contains)) return null;
        String matched = null;
        int matchedLength = 0;
        for (LabTest test : LAB_TESTS) {
            for (String alias : test.aliases()) {
                if (alias.length() > matchedLength && Collections.indexOfSubList(words, List.of(alias.split(" "))) >= 0) {
                    matched = test.name();
                    matchedLength = alias.length();
                }
            }
        }
        return matched;
    }

    private boolean containsValue(ArrayNode values, String name) {
        for (JsonNode value : values) if (name.equalsIgnoreCase(value.path("name").asText())) return true;
        return false;
    }

    private void extractLabValues(String text, JsonNode ocr, ArrayNode values) {
        Map<String, JsonNode> rowConfidence = new HashMap<>();
        for (JsonNode page : ocr.path("pages"))
            for (JsonNode row : page.path("rows"))
                rowConfidence.put(row.path("text").asText().replaceAll("\\s+", " ").trim(), row.path("confidence"));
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
            String name = titleCase(value.group(1).trim());
            if (containsValue(values, name)) continue;
            previous = values.addObject();
            previous.put("name", name);
            JsonNode confidence = rowConfidence.get(cleaned);
            if (confidence != null && confidence.isNumber())
                previous.put("confidence", Math.round(confidence.asDouble() * 100));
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
        String flag = LabResultFlag.evaluate(value.path("value").asText(), value.path("referenceRange").asText(null));
        if (flag != null) value.put("flag", flag);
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
