package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.repository.TreatmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TreatmentService {
    private static final List<String> DOCTORS = List.of("Dr. Aisha Rahman", "Dr. Daniel Lee", "Dr. Nur Izzati");
    private static final List<TreatmentCatalogResponse.PatientOption> PATIENTS = List.of(
            new TreatmentCatalogResponse.PatientOption("PT-10582", "Aisha Lim", "Female · 29", "Penicillin",
                    "Dr. Daniel Lee", "10:30 AM", "ONLINE"),
            new TreatmentCatalogResponse.PatientOption("PT-10614", "Daniel Wong", "Male · 41", "None recorded",
                    "Dr. Aisha Rahman", "11:00 AM", "ONLINE"),
            new TreatmentCatalogResponse.PatientOption("PT-10637", "Siti Aminah", "Female · 35", "Ibuprofen",
                    "Dr. Nur Izzati", "11:30 AM", "WALK_IN"));
    private static final Map<String, TreatmentCatalogResponse.MedicationOption> MEDICATIONS = medicationCatalog();

    private final TreatmentRepository treatments;
    private final ClinicStaffRepository staff;

    public TreatmentService(TreatmentRepository treatments, ClinicStaffRepository staff) {
        this.treatments = treatments;
        this.staff = staff;
    }

    @Transactional(readOnly = true)
    public TreatmentCatalogResponse catalog(ClinicPrincipal principal) {
        verifiedClinic(principal);
        return new TreatmentCatalogResponse(DOCTORS, PATIENTS, List.copyOf(MEDICATIONS.values()));
    }

    @Transactional(readOnly = true)
    public List<TreatmentResponse> list(ClinicPrincipal principal) {
        Clinic clinic = verifiedClinic(principal);
        return treatments.findByClinicIdOrderByVisitDateDescCreatedAtDesc(clinic.getId())
                .stream().map(TreatmentResponse::from).toList();
    }

    @Transactional
    public TreatmentResponse create(ClinicPrincipal principal, TreatmentRequest request) {
        Clinic clinic = verifiedClinic(principal);
        Treatment treatment = new Treatment(clinic);
        apply(treatment, request);
        return TreatmentResponse.from(treatments.save(treatment));
    }

    @Transactional
    public TreatmentResponse update(ClinicPrincipal principal, UUID id, TreatmentRequest request) {
        Clinic clinic = verifiedClinic(principal);
        Treatment treatment = findOwned(id, clinic.getId());
        apply(treatment, request);
        return TreatmentResponse.from(treatment);
    }

    @Transactional
    public void delete(ClinicPrincipal principal, UUID id) {
        Clinic clinic = verifiedClinic(principal);
        treatments.delete(findOwned(id, clinic.getId()));
    }

    private void apply(Treatment treatment, TreatmentRequest request) {
        if (!DOCTORS.contains(request.doctorName().trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a doctor from the available doctor list.");
        TreatmentCatalogResponse.PatientOption patient = PATIENTS.stream()
                .filter(option -> option.reference().equals(request.patientReference().trim()))
                .findFirst().orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Select a patient from the available patient list."));
        if (!patient.name().equals(request.patientName().trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The selected patient details do not match.");
        if (!patient.doctorName().equals(request.doctorName().trim()))
            throw new ApiException(HttpStatus.CONFLICT, "This patient is not booked or queued under the selected doctor.");

        List<TreatmentPrescription> items = new ArrayList<>();
        BigDecimal medicationSubtotal = BigDecimal.ZERO;
        Set<String> medicationCodes = new HashSet<>();
        for (PrescriptionRequest requested : request.prescriptions()) {
            String code = requested.medicationCode().trim();
            if (!medicationCodes.add(code))
                throw new ApiException(HttpStatus.BAD_REQUEST, "Each medication can only be added once per prescription.");
            TreatmentCatalogResponse.MedicationOption medication = MEDICATIONS.get(code);
            if (medication == null)
                throw new ApiException(HttpStatus.BAD_REQUEST, "Select a medication from the available medication list.");
            if (!medication.dosages().contains(requested.dosage().trim()))
                throw new ApiException(HttpStatus.BAD_REQUEST, "Select a valid dosage for " + medication.name() + ".");
            TreatmentPrescription item = new TreatmentPrescription(code, medication.name(), requested.dosage().trim(),
                    requested.quantity(), medication.unitPrice());
            items.add(item);
            medicationSubtotal = medicationSubtotal.add(item.getLineTotal());
        }
        BigDecimal fee = request.consultationFee().setScale(2, RoundingMode.HALF_UP);
        treatment.update(patient.reference(), patient.name(), request.doctorName().trim(), request.visitDate(),
                request.diagnosis().trim(), trimToNull(request.clinicalNotes()), fee,
                medicationSubtotal.setScale(2, RoundingMode.HALF_UP), items);
    }

    private Treatment findOwned(UUID id, UUID clinicId) {
        return treatments.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Treatment record was not found."));
    }

    private Clinic verifiedClinic(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        Clinic clinic = membership.getClinic();
        if (!membership.getUser().isActive() || !clinic.isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This clinic account is disabled.");
        if (clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before managing treatments.");
        return clinic;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Map<String, TreatmentCatalogResponse.MedicationOption> medicationCatalog() {
        Map<String, TreatmentCatalogResponse.MedicationOption> catalog = new LinkedHashMap<>();
        add(catalog, "PCM500", "Paracetamol 500 mg", "tablet", "0.50",
                "1 tablet once daily", "1 tablet twice daily", "1 tablet three times daily");
        add(catalog, "AMOX500", "Amoxicillin 500 mg", "capsule", "1.20",
                "1 capsule twice daily", "1 capsule three times daily");
        add(catalog, "CET10", "Cetirizine 10 mg", "tablet", "0.80",
                "1 tablet once daily", "1 tablet at night");
        add(catalog, "IBU400", "Ibuprofen 400 mg", "tablet", "0.90",
                "1 tablet twice daily after food", "1 tablet three times daily after food");
        return Collections.unmodifiableMap(catalog);
    }

    private static void add(Map<String, TreatmentCatalogResponse.MedicationOption> catalog, String code,
                            String name, String unit, String price, String... dosages) {
        catalog.put(code, new TreatmentCatalogResponse.MedicationOption(
                code, name, unit, new BigDecimal(price), List.of(dosages)));
    }
}
