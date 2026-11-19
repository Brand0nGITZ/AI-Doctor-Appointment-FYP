package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import com.careLink.backend.repository.ClinicRepository;
import com.careLink.backend.service.KkmCertificateReader.KkmDetails;
import com.careLink.backend.service.SsmDocumentReader.SsmDetails;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a clinic's uploaded documents without an administrator: reads the SSM certificate and the KKM practice
 * licence with OCR, compares them with the form, then approves, rejects or asks for a clearer copy, and emails the
 * result to the clinic and the owner. No person reviews applications; a rejected application is removed completely
 * so the clinic can register again.
 */
@Service
public class ClinicVerificationService {
    private static final Logger log = LoggerFactory.getLogger(ClinicVerificationService.class);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    /** Wording only a KKM private clinic certificate carries; an SSM certificate also says "perakuan pendaftaran". */
    private static final List<String> LICENCE_SIGNS = List.of("akta kemudahan dan perkhidmatan jagaan kesihatan swasta",
            "private healthcare facilities and services act", "akta 586", "act 586", "kementerian kesihatan",
            "ministry of health", "klinik perubatan swasta", "private medical clinic", "cawangan kawalan amalan perubatan swasta",
            "ckaps");

    private final ClinicRepository clinics;
    private final CredentialStorageService storage;
    private final OcrProcessor ocr;
    private final RegistrationEmailService emails;
    private final TransactionTemplate transactions;
    private final JsonMapper json;
    private final ClinicApplicationDiscarder discarder;

    public ClinicVerificationService(ClinicRepository clinics, CredentialStorageService storage, OcrProcessor ocr,
                                     RegistrationEmailService emails, PlatformTransactionManager transactionManager,
                                     JsonMapper json, ClinicApplicationDiscarder discarder) {
        this.clinics = clinics; this.storage = storage; this.ocr = ocr; this.emails = emails;
        this.transactions = new TransactionTemplate(transactionManager); this.json = json; this.discarder = discarder;
    }

    /**
     * The outcome of reading both documents. Rejections are facts the documents prove wrong (an expired SSM
     * registration, details that do not match); re-uploads are documents that could not be read clearly enough to
     * judge. Notes are kept with the application as the record of what was read.
     */
    public record Assessment(List<String> rejections, List<String> reuploads, List<String> notes, SsmDetails ssm) {
        public boolean passed() { return rejections.isEmpty() && reuploads.isEmpty(); }
        public List<String> problems() {
            List<String> all = new ArrayList<>(rejections);
            all.addAll(reuploads);
            return List.copyOf(all);
        }
        /** Rejected outright when the documents prove something wrong; otherwise asked to re-upload, or approved. */
        public VerificationStatus outcome() {
            return !rejections.isEmpty() ? VerificationStatus.REJECTED
                    : !reuploads.isEmpty() ? VerificationStatus.ADDITIONAL_INFO : VerificationStatus.VERIFIED;
        }
        public String reason() {
            return String.join("\n", !rejections.isEmpty() ? rejections : reuploads);
        }
    }

    @Async("clinicVerificationExecutor")
    public void verifyInBackground(UUID clinicId) { verify(clinicId); }

    public void verify(UUID clinicId) {
        Clinic snapshot = transactions.execute(status -> clinics.findById(clinicId).map(clinic -> {
            clinic.startAutomaticCheck();
            return clinic;
        }).orElse(null));
        if (snapshot == null || snapshot.getVerificationStatus() != VerificationStatus.PENDING) return;

        String ssmText, licenceText;
        try {
            ssmText = read(snapshot.getCredentialObjectPath());
            licenceText = snapshot.getPracticeLicenceObjectPath() == null ? null : read(snapshot.getPracticeLicenceObjectPath());
        } catch (RuntimeException exception) {
            log.warn("Automatic check for clinic {} could not read the documents: {}", clinicId, exception.getMessage());
            String retry = "The documents could not be read just now because the document reader is offline. "
                    + "Sign in and upload them again in a few minutes.";
            Clinic held = transactions.execute(status -> clinics.findById(clinicId).map(clinic -> {
                clinic.recordAutomaticCheck("UNAVAILABLE", retry, null);
                if (clinic.getVerificationStatus() != VerificationStatus.PENDING) return null;
                clinic.setVerificationStatus(VerificationStatus.ADDITIONAL_INFO, retry);
                return clinic;
            }).orElse(null));
            if (held != null) emails.sendStatus(held);
            return;
        }

        Assessment assessment = withRegisteredElsewhere(assess(snapshot.getName(), snapshot.getRegistrationNumber(),
                snapshot.getPostcode(), ssmText, licenceText, LocalDate.now(CLINIC_ZONE)),
                number -> clinics.existsOtherByCompactRegistrationNumber(SsmDocumentReader.compact(number), clinicId));
        Clinic decided = transactions.execute(status -> clinics.findById(clinicId).map(clinic -> {
            List<String> lines = new ArrayList<>(assessment.problems());
            lines.addAll(assessment.notes());
            clinic.recordAutomaticCheck(assessment.passed() ? "PASSED" : "FAILED", String.join("\n", lines), ssmJson(assessment.ssm()));
            // The application may have changed while the documents were being read; only a pending one is decided.
            if (clinic.getVerificationStatus() != VerificationStatus.PENDING) return null;
            clinic.setVerificationStatus(assessment.outcome(), assessment.passed() ? null : assessment.reason());
            return clinic;
        }).orElse(null));
        if (decided == null) return;
        emails.sendStatus(decided);
        // Nothing of a rejected application is kept: the email above carries the reasons.
        if (decided.getVerificationStatus() == VerificationStatus.REJECTED) discarder.discardRejected(clinicId);
    }

    private String read(String objectPath) {
        CredentialFile file = storage.download(objectPath);
        String filename = file.filename() == null ? "document" : file.filename();
        return ocr.extract(filename, file.contentType().toString(), file.content()).text();
    }

    /** Compares the form with what the documents say. Pure, so it can be tested without OCR. */
    static Assessment assess(String clinicName, String formNumber, String ssmText, String licenceText, LocalDate today) {
        return assess(clinicName, formNumber, null, ssmText, licenceText, today);
    }

    static Assessment assess(String clinicName, String formNumber, String formPostcode, String ssmText, String licenceText,
                             LocalDate today) {
        List<String> rejections = new ArrayList<>(), reuploads = new ArrayList<>(), notes = new ArrayList<>();
        SsmDetails ssm = SsmDocumentReader.read(ssmText);
        if (!ssm.looksLikeSsm()) {
            reuploads.add("The business registration file does not look like an SSM document. It may be the wrong file, or too "
                    + "blurry to read. Upload a clear copy of the SSM e-Info business profile, or the company's SSM certificate.");
        } else if (!ssm.hasNumber()) {
            reuploads.add("No SSM registration number could be read from the business registration file. The copy may be "
                    + "blurry or cut off. Upload a clearer, complete copy.");
        } else {
            String form = SsmDocumentReader.compact(formNumber);
            boolean matches = form.equals(SsmDocumentReader.compact(ssm.registrationNumber()))
                    || form.equals(SsmDocumentReader.compact(ssm.oldRegistrationNumber()))
                    || SsmDocumentReader.compact(ssmText).contains(form) && form.length() >= 8;
            String onDocument = ssm.registrationNumber() != null ? ssm.registrationNumber() : ssm.oldRegistrationNumber();
            if (matches) notes.add("SSM number " + onDocument + " matches the form.");
            else rejections.add("The SSM number on the form (" + formNumber + ") does not match the SSM document (" + onDocument
                    + "). Correct the number or upload the SSM document for this clinic.");
        }
        String ssmLower = ssmText == null ? "" : ssmText.toLowerCase(Locale.ROOT);
        if (ssm.expiryDate() != null && ssm.expiryDate().isBefore(today))
            rejections.add("The SSM business registration expired on " + ssm.expiryDate() + ". Renew it with SSM and upload the new certificate.");
        else if (ssm.expiryDate() == null && ssm.looksLikeSsm() && (ssmLower.contains("expiry date") || ssmLower.contains("tarikh luput")))
            reuploads.add("The business expiry date on the SSM document could not be read. The copy may be blurry. Upload a clearer copy.");
        if (ssm.entityName() != null) {
            if (SsmDocumentReader.namesMatch(clinicName, ssm.entityName())) notes.add("Name on the SSM document matches the clinic name.");
            else notes.add("Name on the SSM document is \"" + ssm.entityName() + "\", which differs from the clinic name \""
                    + clinicName + "\". This is normal when a company runs the clinic under another name.");
        }

        if (licenceText == null || licenceText.isBlank()) {
            reuploads.add("The medical practice licence (KKM Certificate of Registration under Act 586) is missing.");
        } else {
            String lower = licenceText.toLowerCase(Locale.ROOT);
            long signs = LICENCE_SIGNS.stream().filter(lower::contains).count();
            KkmDetails kkm = KkmCertificateReader.read(licenceText);
            if (signs < 1) reuploads.add("The practice licence could not be read as a KKM Certificate of Registration for a "
                    + "private medical clinic (Borang B, Act 586). It may be blurry, unclear or the wrong file. Upload a clear copy "
                    + "of the certificate.");
            else if (!kkm.readable()) reuploads.add("The clinic name on the KKM certificate (Borang B) could not be read. The copy "
                    + "may be blurry or cut off. Upload a clearer copy.");
            else compareLicence(kkm, clinicName, formPostcode, ssm, rejections, notes);
        }
        return new Assessment(List.copyOf(rejections), List.copyOf(reuploads), List.copyOf(notes), ssm);
    }

    /**
     * The KKM certificate must be for the clinic on the form, and for the business on the SSM document: a sole
     * proprietor's clinic has the same name on both, while a company's certificate names the company as its holder.
     */
    private static void compareLicence(KkmDetails kkm, String clinicName, String formPostcode, SsmDetails ssm,
                                       List<String> rejections, List<String> notes) {
        if (kkm.clinicName() != null && !SsmDocumentReader.namesMatch(clinicName, kkm.clinicName()))
            rejections.add("The clinic name on the KKM certificate (\"" + kkm.clinicName() + "\") does not match the clinic name "
                    + "on the form (\"" + clinicName + "\").");
        boolean ssmRead = ssm.entityName() != null || ssm.ownerName() != null;
        boolean sameBusiness = SsmDocumentReader.namesMatch(kkm.clinicName(), ssm.entityName())
                || SsmDocumentReader.namesMatch(kkm.holder(), ssm.entityName())
                || SsmDocumentReader.namesMatch(kkm.holder(), ssm.ownerName());
        if (ssmRead && !sameBusiness)
            rejections.add("The KKM certificate is for \"" + (kkm.clinicName() != null ? kkm.clinicName() : kkm.holder())
                    + "\", which does not match the business on the SSM document (\""
                    + (ssm.entityName() != null ? ssm.entityName() : ssm.ownerName()) + "\").");
        if (formPostcode != null && kkm.postcode() != null && !kkm.postcode().equals(formPostcode.trim()))
            rejections.add("The clinic address on the KKM certificate (postcode " + kkm.postcode() + ") does not match the "
                    + "address on the form (postcode " + formPostcode.trim() + ").");
        notes.add("KKM certificate " + (kkm.registrationNumber() == null ? "" : kkm.registrationNumber() + " ") + "read: clinic \""
                + kkm.clinicName() + "\", holder \"" + kkm.holder() + "\"" + (kkm.personInCharge() == null ? "" : ", person in charge \""
                + kkm.personInCharge() + "\"") + ".");
    }

    /**
     * Holds the application when the SSM certificate's new or old number already belongs to another clinic. The form
     * may give the old number while the other clinic registered the new one, so the duplicate check on submit cannot
     * catch this; only the document shows both.
     */
    static Assessment withRegisteredElsewhere(Assessment assessment, Predicate<String> registeredToAnotherClinic) {
        SsmDetails ssm = assessment.ssm();
        if (ssm == null) return assessment;
        Optional<String> taken = Stream.of(ssm.registrationNumber(), ssm.oldRegistrationNumber())
                .filter(number -> number != null && !SsmDocumentReader.compact(number).isEmpty())
                .filter(registeredToAnotherClinic)
                .findFirst();
        if (taken.isEmpty()) return assessment;
        List<String> rejections = new ArrayList<>(assessment.rejections());
        rejections.add("The SSM certificate (" + taken.get() + ") is already registered to another CareLink clinic. Each clinic "
                + "can only register once. If this is your clinic, log in with the account that registered it.");
        return new Assessment(List.copyOf(rejections), assessment.reuploads(), assessment.notes(), ssm);
    }

    private String ssmJson(SsmDetails ssm) {
        if (ssm == null) return null;
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("registrationNumber", ssm.registrationNumber());
        fields.put("oldRegistrationNumber", ssm.oldRegistrationNumber());
        fields.put("entityName", ssm.entityName());
        fields.put("address", ssm.address());
        fields.put("postcode", ssm.postcode());
        fields.put("city", ssm.city());
        fields.put("state", ssm.state());
        fields.put("ownerName", ssm.ownerName());
        fields.put("expiryDate", ssm.expiryDate() == null ? null : ssm.expiryDate().toString());
        try { return json.writeValueAsString(fields); }
        catch (RuntimeException exception) { return null; }
    }
}
