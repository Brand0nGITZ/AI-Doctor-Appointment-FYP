package com.careLink.backend.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the key fields from the OCR text of an SSM document: a company's Section 17 certificate or e-Info
 * company profile, or a business's registration certificate or e-Info business profile.
 *
 * <p>Since October 2019 SSM numbers have 12 digits: the registration year, a two-digit entity type and a
 * six-digit sequence, e.g. 201901000005. Older numbers such as 1234567-A (companies) or JM0123456-X
 * (businesses) are still printed beside them, so both are read.
 */
public final class SsmDocumentReader {
    private SsmDocumentReader() {}

    public record SsmDetails(boolean looksLikeSsm, String registrationNumber, String oldRegistrationNumber,
                             String entityName, String address, String postcode, String city, String state,
                             String ownerName, LocalDate expiryDate) {
        public boolean hasNumber() { return registrationNumber != null || oldRegistrationNumber != null; }
    }

    private static final List<String> SSM_SIGNS = List.of("suruhanjaya syarikat malaysia", "companies commission of malaysia",
            "ssm", "akta syarikat 2016", "companies act 2016", "akta pendaftaran perniagaan", "registration of businesses act",
            "pendaftaran perniagaan", "business registration", "e-info", "maklumat syarikat", "maklumat perniagaan");
    private static final Pattern NEW_NUMBER = Pattern.compile("(?<!\\d)((?:19|20)\\d{2})[\\s-]?(\\d{2})[\\s-]?(\\d{6})(?!\\d)");
    private static final Pattern OLD_COMPANY = Pattern.compile("(?<![\\w-])(\\d{4,7}\\s?-\\s?[A-Z])(?![\\w])");
    private static final Pattern OLD_BUSINESS = Pattern.compile("(?<![\\w-])([A-Z]{2}\\d{7}\\s?-\\s?[A-Z]|\\d{9}\\s?-\\s?[A-Z])(?![\\w])");
    /** "59100 KUALA LUMPUR", or "47301, PETALING JAYA" as the e-Info business profile prints it. */
    private static final Pattern POSTCODE_CITY = Pattern.compile("(?<!\\d)(\\d{5}),?\\s+([A-Za-z][A-Za-z .'-]{1,40})");
    private static final Pattern DATE = Pattern.compile("(\\d{1,2})[-/. ](\\d{1,2}|[A-Za-z]{3,9})[-/. ](\\d{4})");

    private static final List<String> NAME_LABELS = List.of("nama syarikat", "company name", "name of company",
            "nama perniagaan", "business name", "name of business", "nama", "name");
    /** SSM's e-Info business profile spells it "PRINCIPLE PLACE OF BUSINESS". */
    private static final List<String> ADDRESS_LABELS = List.of("alamat utama perniagaan", "principal place of business",
            "principle place of business",
            "alamat perniagaan", "business address", "alamat berdaftar", "registered address", "alamat", "address");
    private static final List<String> OWNER_LABELS = List.of("nama pemilik", "pemilik", "owner", "nama pengarah",
            "pengarah", "director", "nama rakan kongsi", "partner");
    private static final List<String> EXPIRY_LABELS = List.of("tarikh luput", "business expiry date", "expiry date", "date of expiry", "tamat tempoh");
    /** Words that start a new labelled field, so a multi-line address stops before them. */
    private static final List<String> FIELD_STARTS = List.of("no. pendaftaran", "no pendaftaran", "registration no", "no. syarikat",
            "no. kp", "no. telefon", "nombor", "tarikh", "date", "jenis", "type",
            "status", "pemilik", "owner", "pengarah", "director", "aktiviti", "activity", "nature", "modal", "capital",
            "nama", "name", "kod", "code", "telefon", "phone");

    private static final Map<String, String> STATES = new LinkedHashMap<>();
    static {
        STATES.put("wilayah persekutuan kuala lumpur", "Kuala Lumpur"); STATES.put("kuala lumpur", "Kuala Lumpur");
        STATES.put("wilayah persekutuan putrajaya", "Putrajaya"); STATES.put("putrajaya", "Putrajaya");
        STATES.put("wilayah persekutuan labuan", "Labuan"); STATES.put("labuan", "Labuan");
        STATES.put("pulau pinang", "Penang"); STATES.put("penang", "Penang");
        STATES.put("negeri sembilan", "Negeri Sembilan"); STATES.put("melaka", "Melaka"); STATES.put("malacca", "Melaka");
        STATES.put("selangor", "Selangor"); STATES.put("johor", "Johor"); STATES.put("kedah", "Kedah");
        STATES.put("kelantan", "Kelantan"); STATES.put("pahang", "Pahang"); STATES.put("perak", "Perak");
        STATES.put("perlis", "Perlis"); STATES.put("sabah", "Sabah"); STATES.put("sarawak", "Sarawak");
        STATES.put("terengganu", "Terengganu");
    }

    public static SsmDetails read(String text) {
        String source = text == null ? "" : text;
        List<String> lines = source.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        String lower = source.toLowerCase(Locale.ROOT);
        boolean looksLikeSsm = SSM_SIGNS.stream().anyMatch(lower::contains);

        String number = null;
        Matcher newNumber = NEW_NUMBER.matcher(source);
        while (newNumber.find()) {
            int year = Integer.parseInt(newNumber.group(1));
            if (year >= 1900 && year <= LocalDate.now().getYear()) { number = newNumber.group(1) + newNumber.group(2) + newNumber.group(3); break; }
        }
        String old = firstGroup(OLD_BUSINESS, source);
        if (old == null) old = firstGroup(OLD_COMPANY, source);
        if (old != null) old = old.replaceAll("\\s", "").toUpperCase(Locale.ROOT);

        String name = labelled(lines, NAME_LABELS, false);
        if (name == null) name = lines.stream().filter(line -> line.toUpperCase(Locale.ROOT).matches(".*\\b(SDN\\.? ?BHD\\.?|BERHAD|ENTERPRISE|KLINIK|CLINIC)\\b.*")
                && !line.toLowerCase(Locale.ROOT).contains("suruhanjaya")).findFirst()
                // OCR specks can garble a label ("Nama a Perniagaan : X"), so keep only what follows an early colon.
                .map(line -> line.indexOf(':') >= 0 && line.indexOf(':') < 40 ? line.substring(line.indexOf(':') + 1) : line)
                .orElse(null);
        String address = labelled(lines, ADDRESS_LABELS, true);
        String owner = currentOwner(lines);
        if (owner == null) owner = labelled(lines, OWNER_LABELS, false);
        if (owner != null) owner = owner.replaceAll("\\(?\\d{6}-?\\d{2}-?\\d{4}\\)?", "").replaceAll("\\s{2,}", " ").trim(); // drop IC numbers

        String postcode = null, city = null, state = null;
        String place = address == null ? source : address;
        Matcher postal = POSTCODE_CITY.matcher(place);
        if (postal.find()) {
            postcode = postal.group(1);
            String raw = postal.group(2).trim();
            // Only a state printed after the city is dropped, so a city that starts with a state's name (Johor Bahru) stays whole.
            city = raw.replaceAll("(?i)[ ,]+(" + String.join("|", STATES.keySet()) + ")\\b.*$", "").replaceAll("[ ,.]+$", "").trim();
            // Kuala Lumpur, Putrajaya, Melaka and Labuan are both the city and the state.
            if (city.isEmpty()) city = STATES.keySet().stream().filter(known -> raw.toLowerCase(Locale.ROOT).startsWith(known))
                    .findFirst().map(known -> raw.substring(0, known.length())).orElse(null);
        }
        String placeLower = place.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : STATES.entrySet())
            if (placeLower.contains(entry.getKey())) { state = entry.getValue(); break; }
        if (address != null && postcode != null) {
            int cut = address.indexOf(postcode);
            if (cut > 0) address = address.substring(0, cut).replaceAll("[ ,]+$", "").trim();
        }

        String expiryText = labelled(lines, EXPIRY_LABELS, false);
        LocalDate expiry = expiryText == null ? null : parseDate(expiryText);
        return new SsmDetails(looksLikeSsm, number, old, tidy(name), tidy(address), postcode, tidy(city), state, tidy(owner), expiry);
    }

    /** Text after a label on the same line ("Nama Syarikat : ABC SDN BHD"), or the next line when the label stands alone. */
    private static String labelled(List<String> lines, List<String> labels, boolean multiLine) {
        for (String label : labels) {
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                String lowerLine = line.toLowerCase(Locale.ROOT);
                int at = lowerLine.indexOf(label);
                if (at < 0 || at > 3) continue;
                String rest = line.substring(at + label.length()).replaceFirst("^\\s*(/[^:]*)?[:：]?\\s*", "").trim();
                // Bilingual labels: "Nama Syarikat / Company Name : ..."
                rest = rest.replaceFirst("^(?i)(company name|business name|registered address|business address|owner|expiry date)\\s*[:：]?\\s*", "").trim();
                StringBuilder value = new StringBuilder(rest);
                int next = index + 1;
                if (value.isEmpty() && next < lines.size()) value.append(lines.get(next++));
                if (multiLine) {
                    while (next < lines.size() && !startsField(lines.get(next)) && value.length() < 200) {
                        // A street line that wrapped ("TMN MOUNT" / "AUSTIN") continues with a space; the postcode line starts a new part.
                        String separator = value.toString().endsWith(",") ? " "
                                : POSTCODE_CITY.matcher(lines.get(next)).find() ? ", " : " ";
                        value.append(separator).append(lines.get(next));
                        if (POSTCODE_CITY.matcher(lines.get(next)).find()) {
                            next++;
                            // The state is often printed on its own line under the postcode.
                            if (next < lines.size() && isState(lines.get(next))) value.append(", ").append(lines.get(next++));
                            break;
                        }
                        next++;
                    }
                    // Include the postcode line that follows an address.
                    if (!POSTCODE_CITY.matcher(value).find() && next < lines.size() && POSTCODE_CITY.matcher(lines.get(next)).find())
                        value.append(", ").append(lines.get(next));
                }
                String found = value.toString().replaceAll("^[:\\s]+", "").trim();
                if (!found.isEmpty() && !isLabelLine(found) && !isBareLabel(found)) return found;
            }
        }
        return null;
    }

    /**
     * The e-Info business profile prints each owner in its own section ("INFORMATION OF CURRENT OWNER", then
     * "INFORMATION OF PREVIOUS OWNER"). The owner is the first NAME under the current owner heading.
     */
    private static String currentOwner(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            String lower = lines.get(index).toLowerCase(Locale.ROOT);
            if (!lower.contains("current owner") && !lower.contains("pemilik semasa")) continue;
            List<String> section = new ArrayList<>();
            for (int next = index + 1; next < lines.size() && next < index + 6; next++) {
                String line = lines.get(next).toLowerCase(Locale.ROOT);
                if (line.contains("previous owner") || line.contains("pemilik terdahulu")) break;
                section.add(lines.get(next));
            }
            String name = labelled(section, List.of("name", "nama"), false);
            if (name != null) return name;
        }
        return null;
    }

    /** A label printed where its value should be, as when the value was left out: "NAME" then "REGISTRATION NO.". */
    private static boolean isBareLabel(String value) {
        return value.toLowerCase(Locale.ROOT).trim().matches("(registration no\\.?|no\\.? pendaftaran|principl[ea] place of business"
                + "|business ownership|business start date|registration date|business expiry date|residential address"
                + "|ic \\((old|new)\\)|date of birth|status|name|nama)");
    }

    private static boolean isState(String line) {
        return STATES.containsKey(line.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "").trim());
    }

    /** A line that is itself a "Label : value" or a bare bilingual label, rather than a value. */
    private static boolean isLabelLine(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        return colon >= 0 && colon < 40 || lower.contains(" / ") && lower.matches(".*(address|name|alamat|nama).*");
    }

    private static boolean startsField(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        return FIELD_STARTS.stream().anyMatch(lower::startsWith) || lower.contains(":") && lower.indexOf(':') < 30 && !lower.matches(".*\\d{5}.*");
    }

    private static String firstGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static LocalDate parseDate(String text) {
        Matcher matcher = DATE.matcher(text);
        if (!matcher.find()) return null;
        String normalised = matcher.group(1) + " " + matcher.group(2) + " " + matcher.group(3);
        for (String pattern : List.of("d M yyyy", "d MMM yyyy", "d MMMM yyyy")) {
            try { return LocalDate.parse(normalised, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)); }
            catch (DateTimeParseException ignored) { /* try the next format */ }
        }
        return null;
    }

    private static String tidy(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("\\s{2,}", " ").replaceAll("^[,;:\\s]+|[,;:\\s]+$", "").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    /** Lower-case letters and digits only, so "201901000005" matches "2019-01-000005" and "1234567-A" matches "1234567A". */
    public static String compact(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** True when the two names share most of their distinctive words (ignoring Sdn Bhd, Klinik and similar). */
    public static boolean namesMatch(String formName, String documentName) {
        Set<String> form = distinctiveWords(formName), document = distinctiveWords(documentName);
        if (form.isEmpty() || document.isEmpty()) return false;
        // OCR often drops the space between words ("SERIDAMAI"), so also compare the names run together.
        String formJoined = String.join("", form), documentJoined = String.join("", document);
        if (formJoined.length() >= 4 && documentJoined.length() >= 4
                && (formJoined.contains(documentJoined) || documentJoined.contains(formJoined))) return true;
        long shared = form.stream().filter(document::contains).count();
        return shared >= Math.max(1, Math.round(Math.min(form.size(), document.size()) * 0.6));
    }

    private static final Set<String> COMMON_WORDS = Set.of("sdn", "bhd", "berhad", "klinik", "clinic", "the", "and", "dan",
            "enterprise", "plt", "medical", "centre", "center", "perubatan", "pusat", "co", "&");

    private static Set<String> distinctiveWords(String name) {
        if (name == null) return Set.of();
        Set<String> words = new LinkedHashSet<>();
        for (String word : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").split("\\s+"))
            if (!word.isBlank() && !COMMON_WORDS.contains(word)) words.add(word);
        return words;
    }
}
