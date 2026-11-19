package com.careLink.backend.service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the OCR text of KKM's Borang B, the Certificate of Registration of a Private Medical Clinic under the Private
 * Healthcare Facilities and Services Act 1998 (Act 586):
 *
 * <pre>
 * NO. PENDAFTARAN: ...
 * Diperakui bahawa: (holder of the certificate)
 * ... klinik perubatan swasta yang *dikenali/akan dikenali sebagai: (clinic name)
 * yang terletak di: (clinic address, several lines)
 * di bawah terma-terma dan syarat-syarat ...
 * Nama orang yang bertanggungjawab: (doctor in charge)
 * </pre>
 *
 * Borang B has no expiry date; the registration stays valid until KKM revokes it.
 */
public final class KkmCertificateReader {
    private KkmCertificateReader() {}

    public record KkmDetails(boolean looksLikeKkm, String registrationNumber, String holder, String clinicName,
                             String address, String postcode, String personInCharge) {
        /** Enough was read to compare the certificate with the SSM document and the form. */
        public boolean readable() { return clinicName != null || holder != null; }
    }

    private static final List<String> SIGNS = List.of("borang b", "akta kemudahan dan perkhidmatan jagaan kesihatan swasta",
            "klinik perubatan swasta", "private medical clinic", "kementerian kesihatan", "ministry of health", "akta 586",
            "act 586", "ckaps", "perakuan untuk menubuhkan");
    private static final Pattern POSTCODE = Pattern.compile("(?<!\\d)(\\d{5})(?!\\d)");

    public static KkmDetails read(String text) {
        String source = text == null ? "" : text;
        List<String> lines = source.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        String lower = source.toLowerCase(Locale.ROOT);
        long signs = SIGNS.stream().filter(lower::contains).count();

        String number = after(lines, "no. pendaftaran", "no pendaftaran");
        String holder = after(lines, "diperakui bahawa");
        if (holder == null) holder = lineBefore(lines, "diperakui bahawa");
        String clinicName = after(lines, "dikenali sebagai", "nama klinik");
        String address = address(lines);
        String postcode = null;
        if (address != null) {
            Matcher matcher = POSTCODE.matcher(address);
            if (matcher.find()) postcode = matcher.group(1);
        }
        String person = after(lines, "nama orang yang bertanggungjawab", "nama orang yang bertanggung jawab");
        return new KkmDetails(signs >= 2, tidy(number), tidy(holder), tidy(clinicName), tidy(address), postcode, tidy(person));
    }

    /** The value after a label on the same line, or on the next line when the label ends its line. */
    private static String after(List<String> lines, String... labels) {
        for (int index = 0; index < lines.size(); index++) {
            String lowerLine = lines.get(index).toLowerCase(Locale.ROOT);
            for (String label : labels) {
                int at = lowerLine.indexOf(label);
                if (at < 0) continue;
                String rest = clean(lines.get(index).substring(at + label.length()));
                if (!rest.isEmpty()) return rest;
                if (index + 1 < lines.size() && isValue(lines.get(index + 1))) return clean(lines.get(index + 1));
                return null;
            }
        }
        return null;
    }

    /** The holder's name is often printed just above the "Diperakui bahawa" line, so OCR reads it first. */
    private static String lineBefore(List<String> lines, String label) {
        for (int index = 1; index < lines.size(); index++)
            if (lines.get(index).toLowerCase(Locale.ROOT).contains(label) && isValue(lines.get(index - 1))
                    && !isHeading(lines.get(index - 1)))
                return clean(lines.get(index - 1));
        return null;
    }

    /** A printed heading of the form, never a holder's name. */
    private static boolean isHeading(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        return line.length() > 80 || List.of("pendaftaran", "swasta", "akta", "perakuan", "borang", "peraturan", "menyediakan",
                "subperaturan", "kesihatan", "no. siri").stream().anyMatch(lower::contains);
    }

    /** "yang terletak di:" followed by the address, which runs until "di bawah terma-terma". */
    private static String address(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            String lowerLine = lines.get(index).toLowerCase(Locale.ROOT);
            int at = lowerLine.indexOf("terletak di");
            if (at < 0) continue;
            StringBuilder value = new StringBuilder(trimComma(clean(lines.get(index).substring(at + "terletak di".length()))));
            for (int next = index + 1; next < lines.size() && next <= index + 4; next++) {
                String line = lines.get(next);
                String lowerNext = line.toLowerCase(Locale.ROOT);
                if (lowerNext.contains("di bawah") || lowerNext.contains("terma") || lowerNext.contains(":")
                        || lowerNext.contains("kemudahan") || lowerNext.contains("akta") || lowerNext.contains("1998")) break;
                if (!value.isEmpty()) value.append(", ");
                value.append(trimComma(line));
            }
            return value.isEmpty() ? null : value.toString();
        }
        return null;
    }

    private static String trimComma(String value) {
        return value.trim().replaceAll("[,\\s]+$", "");
    }

    private static boolean isValue(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        return !lower.contains(":") && !lower.startsWith("(") && !lower.contains("dengan ini") && !lower.contains("yang terletak")
                && !lower.contains("pemegang perakuan") && !lower.contains("klinik perubatan swasta yang");
    }

    private static String clean(String value) {
        return value.replaceFirst("^\\s*[:：.]?\\s*", "").replaceAll("\\(?pemegang perakuan pendaftaran\\)?", "").trim();
    }

    private static String tidy(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("\\s{2,}", " ").replaceAll("^[,;:.\\s]+|[,;:\\s]+$", "").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
