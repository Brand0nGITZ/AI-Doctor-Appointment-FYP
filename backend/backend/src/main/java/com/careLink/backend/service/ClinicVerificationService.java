package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import com.careLink.backend.repository.ClinicRepository;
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
 * licence with OCR, compares them with the form, then approves the clinic or asks for the missing documents,
 * and emails the result. Administrators can still open any application and change the decision.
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

    public ClinicVerificationService(ClinicRepository clinics, CredentialStorageService storage, OcrProcessor ocr,
                                     RegistrationEmailService emails, PlatformTransactionManager transactionManager,
                                     JsonMapper json) {
        this.clinics = clinics; this.storage = storage; this.ocr = ocr; this.emails = emails;
        this.transactions = new TransactionTemplate(transactionManager); this.json = json;
    }

    /** The outcome of reading both documents. Problems hold the application; notes are shown to administrators only. */
    public record Assessment(List<String> problems, List<String> notes, SsmDetails ssm) {
        public boolean passed() { return problems.isEmpty(); }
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
            transactions.executeWithoutResult(status -> clinics.findById(clinicId).ifPresent(clinic -> clinic.recordAutomaticCheck(
                    "UNAVAILABLE", "The documents could not be read automatically (the OCR service is unavailable). "
                            + "An administrator will review this application.", null)));
            emails.sendStatus(snapshot); // "registration received": an administrator decides instead
            return;
        }

        Assessment assessment = withRegisteredElsewhere(assess(snapshot.getName(), snapshot.getRegistrationNumber(), ssmText,
                licenceText, LocalDate.now(CLINIC_ZONE)), number -> clinics.existsOtherByCompactRegistrationNumber(
                SsmDocumentReader.compact(number), clinicId));
        Clinic decided = transactions.execute(status -> clinics.findById(clinicId).map(clinic -> {
            List<String> lines = new ArrayList<>(assessment.problems());
            lines.addAll(assessment.notes());
            clinic.recordAutomaticCheck(assessment.passed() ? "PASSED" : "FAILED", String.join("\n", lines), ssmJson(assessment.ssm()));
            // An administrator may have decided while the documents were being read; their decision stands.
            if (clinic.getVerificationStatus() != VerificationStatus.PENDING) return null;
            clinic.setVerificationStatus(assessment.passed() ? VerificationStatus.VERIFIED : VerificationStatus.ADDITIONAL_INFO,
                    assessment.passed() ? null : String.join("\n", assessment.problems()));
            return clinic;
        }).orElse(null));
        if (decided != null) emails.sendStatus(decided);
    }

    private String read(String objectPath) {
        CredentialFile file = storage.download(objectPath);
        String filename = file.filename() == null ? "document" : file.filename();
        return ocr.extract(filename, file.contentType().toString(), file.content()).text();
    }

    /** Compares the form with what the documents say. Pure, so it can be tested without OCR. */
    static Assessment assess(String clinicName, String formNumber, String ssmText, String licenceText, LocalDate today) {
        List<String> problems = new ArrayList<>(), notes = new ArrayList<>();
        SsmDetails ssm = SsmDocumentReader.read(ssmText);
        if (!ssm.looksLikeSsm()) {
            problems.add("The business registration file does not look like an SSM document. Upload the SSM certificate "
                    + "(Section 17 for companies, or the business registration certificate) or a current SSM e-Info profile.");
        } else if (!ssm.hasNumber()) {
            problems.add("No SSM registration number could be read from the business registration file. Upload a clearer, complete copy.");
        } else {
            String form = SsmDocumentReader.compact(formNumber);
            boolean matches = form.equals(SsmDocumentReader.compact(ssm.registrationNumber()))
                    || form.equals(SsmDocumentReader.compact(ssm.oldRegistrationNumber()))
                    || SsmDocumentReader.compact(ssmText).contains(form) && form.length() >= 8;
            String onDocument = ssm.registrationNumber() != null ? ssm.registrationNumber() : ssm.oldRegistrationNumber();
            if (matches) notes.add("SSM number " + onDocument + " matches the form.");
            else problems.add("The SSM number on the form (" + formNumber + ") does not match the SSM document (" + onDocument
                    + "). Correct the number or upload the SSM document for this clinic.");
        }
        if (ssm.expiryDate() != null && ssm.expiryDate().isBefore(today))
            problems.add("The SSM business registration expired on " + ssm.expiryDate() + ". Renew it with SSM and upload the new certificate.");
        if (ssm.entityName() != null) {
            if (SsmDocumentReader.namesMatch(clinicName, ssm.entityName())) notes.add("Name on the SSM document matches the clinic name.");
            else notes.add("Name on the SSM document is \"" + ssm.entityName() + "\", which differs from the clinic name \""
                    + clinicName + "\". This is normal when a company runs the clinic under another name.");
        }

        if (licenceText == null || licenceText.isBlank()) {
            problems.add("The medical practice licence (KKM Certificate of Registration under Act 586) is missing.");
        } else {
            String lower = licenceText.toLowerCase(Locale.ROOT);
            long signs = LICENCE_SIGNS.stream().filter(lower::contains).count();
            if (signs < 1) problems.add("The practice licence does not look like a KKM Certificate of Registration for a private "
                    + "medical clinic (Act 586). Upload a clear copy of the certificate.");
            else if (SsmDocumentReader.namesMatch(clinicName, licenceText.replace('\n', ' ')))
                notes.add("Practice licence mentions the clinic name.");
            else notes.add("Practice licence is a KKM certificate, but the clinic name could not be found on it.");
        }
        return new Assessment(List.copyOf(problems), List.copyOf(notes), ssm);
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
        List<String> problems = new ArrayList<>(assessment.problems());
        problems.add("The SSM certificate (" + taken.get() + ") is already registered to another CareLink clinic. Each clinic "
                + "can only register once. If this is your clinic, log in with the account that registered it.");
        return new Assessment(List.copyOf(problems), assessment.notes(), ssm);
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
