package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.repository.TreatmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TreatmentService {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final Map<String, TreatmentCatalogResponse.MedicationOption> MEDICATIONS = medicationCatalog();
    private final TreatmentRepository treatments;
    private final ClinicStaffRepository staff;
    private final AppointmentRepository appointments;
    private final InvoiceService invoices;
    private final ApplicationEventPublisher events;

    public TreatmentService(TreatmentRepository treatments, ClinicStaffRepository staff, AppointmentRepository appointments,
                            InvoiceService invoices, ApplicationEventPublisher events) {
        this.treatments = treatments; this.staff = staff; this.appointments = appointments; this.invoices = invoices;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public TreatmentCatalogResponse catalog(ClinicPrincipal principal, UUID appointmentId) {
        ClinicStaff doctor = verifiedDoctor(principal);
        Appointment appointment = ownAppointment(appointmentId, doctor);
        if (!"IN_CONSULTATION".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "Start this patient from your queue before recording the consultation.");
        return new TreatmentCatalogResponse(List.of(doctor.getUser().getFullName()), List.of(patientOption(appointment)),
                List.copyOf(MEDICATIONS.values()));
    }

    @Transactional(readOnly = true)
    public List<TreatmentResponse> list(ClinicPrincipal principal) {
        ClinicStaff doctor = verifiedDoctor(principal);
        return treatments.findByClinicIdAndDoctorStaffIdOrderByVisitDateDescCreatedAtDesc(
                        doctor.getClinic().getId(), doctor.getId()).stream()
                .map(TreatmentResponse::from).toList();
    }

    /** CLI-142: the doctor's visits whose patient asked for a medical report that is not written yet, soonest due first. */
    @Transactional(readOnly = true)
    public List<TreatmentResponse> waitingReportRequests(ClinicPrincipal principal) {
        ClinicStaff doctor = verifiedDoctor(principal);
        return treatments.findByClinicIdAndDoctorStaffIdOrderByVisitDateDescCreatedAtDesc(
                        doctor.getClinic().getId(), doctor.getId()).stream()
                .filter(Treatment::isMedicalReportWaiting)
                .sorted(Comparator.comparing(Treatment::getMedicalReportDueAt))
                .map(TreatmentResponse::from).toList();
    }

    @Transactional
    public TreatmentResponse create(ClinicPrincipal principal, TreatmentRequest request) {
        ClinicStaff doctor = verifiedDoctor(principal);
        Appointment appointment = ownAppointment(request.appointmentId(), doctor);
        if (treatments.existsByAppointmentId(appointment.getId()))
            throw new ApiException(HttpStatus.CONFLICT, "A treatment record already exists for this appointment.");
        Treatment treatment = new Treatment(doctor.getClinic(), doctor, appointment);
        apply(treatment, request, doctor, appointment);
        Treatment saved = treatments.save(treatment);
        invoices.createFor(saved);
        return TreatmentResponse.from(saved);
    }

    @Transactional
    public TreatmentResponse update(ClinicPrincipal principal, UUID id, TreatmentRequest request) {
        ClinicStaff doctor = verifiedDoctor(principal);
        Treatment treatment = findOwned(id, doctor);
        Appointment appointment = ownAppointment(request.appointmentId(), doctor);
        if (treatment.getAppointment() != null && !treatment.getAppointment().getId().equals(appointment.getId()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The appointment cannot be changed on a saved treatment.");
        invoices.ensureEditable(treatment);
        applyDetails(treatment, request, doctor, appointment);
        invoices.syncAfterEdit(treatment);
        return TreatmentResponse.from(treatment);
    }

    /** The treating doctor writes or edits the visit's medical report; paid visits too, since claims come after payment. */
    @Transactional
    public TreatmentResponse writeMedicalReport(ClinicPrincipal principal, UUID id, TreatmentMedicalReportRequest request) {
        Treatment treatment = findOwned(id, verifiedDoctor(principal));
        boolean firstReport = treatment.writeMedicalReport(request.symptoms().trim(), request.diagnosis().trim(),
                request.treatmentReasons().trim());
        if (firstReport) reportReadyAlert(treatment).ifPresent(events::publishEvent);
        return TreatmentResponse.from(treatment);
    }

    /** Tells the patient their report is ready; empty for a walk-in with no app account. */
    static Optional<AppointmentDecisionAlerts.Alert> reportReadyAlert(Treatment treatment) {
        PatientRecord patient = treatment.getAppointment() == null ? null
                : treatment.getAppointment().getPatient().getPatientRecord();
        if (patient == null) return Optional.empty();
        return Optional.of(new AppointmentDecisionAlerts.Alert(patient.getId(), "Medical report ready",
                treatment.getDoctorName() + " wrote the medical report for your visit on "
                        + treatment.getVisitDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) + ".",
                Map.of("type", "MEDICAL_REPORT_READY", "treatmentId", treatment.getId().toString())));
    }

    @Transactional
    public void delete(ClinicPrincipal principal, UUID id) {
        ClinicStaff doctor = verifiedDoctor(principal);
        Treatment treatment = findOwned(id, doctor);
        invoices.deleteFor(treatment);
        treatments.delete(treatment);
    }

    private void apply(Treatment treatment, TreatmentRequest request, ClinicStaff doctor, Appointment appointment) {
        if (!"WAITING".equals(appointment.getStatus()) && !"IN_CONSULTATION".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "This appointment is not available for consultation.");
        if ("WAITING".equals(appointment.getStatus()) && "ONLINE".equals(appointment.getBookingSource())
                && appointment.getAttendanceCheckedInAt() == null)
            throw new ApiException(HttpStatus.CONFLICT,
                    "The patient must complete attendance check-in before treatment can be recorded.");
        applyDetails(treatment, request, doctor, appointment);
        if ("WAITING".equals(appointment.getStatus())) appointment.startConsultation();
        appointment.complete();
    }

    private void applyDetails(Treatment treatment, TreatmentRequest request, ClinicStaff doctor, Appointment appointment) {
        if (!doctor.getUser().getFullName().equals(request.doctorName().trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The treatment must be recorded under your doctor account.");
        ClinicPatient patient = appointment.getPatient();
        if (!patient.getReference().equals(request.patientReference().trim())
                || !patient.getFullName().equals(request.patientName().trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The selected patient details do not match the appointment.");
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
            item.setReminderTimes(reminderTimes(medication.name(), item.getDosage(), requested.reminderTimes()));
            items.add(item);
            medicationSubtotal = medicationSubtotal.add(item.getLineTotal());
        }
        BigDecimal fee = request.consultationFee().setScale(2, RoundingMode.HALF_UP);
        treatment.update(patient.getReference(), patient.getFullName(), doctor.getUser().getFullName(), request.visitDate(),
                request.diagnosis().trim(), trimToNull(request.clinicalNotes()), fee,
                medicationSubtotal.setScale(2, RoundingMode.HALF_UP), items);
    }

    /** The doctor may move the reminder times but not add or drop a dose: "twice daily" still needs two times. */
    private static List<LocalTime> reminderTimes(String medicine, String dosage, List<LocalTime> typed) {
        if (typed == null || typed.isEmpty()) return List.of();
        int perDay = MedicationSchedule.timesFor(dosage).size();
        if (perDay == 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, medicine + " is taken when needed, so it has no reminder times.");
        if (typed.size() != perDay || typed.stream().anyMatch(Objects::isNull))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter " + perDay + " reminder time" + (perDay == 1 ? "" : "s") + " for " + medicine + ".");
        List<LocalTime> times = typed.stream().map(time -> time.truncatedTo(ChronoUnit.MINUTES)).distinct().sorted().toList();
        if (times.size() != perDay)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Each reminder time for " + medicine + " must be different.");
        return times;
    }

    private TreatmentCatalogResponse.PatientOption patientOption(Appointment appointment) {
        ClinicPatient patient = appointment.getPatient();
        String gender = patient.getGender() == null ? "Not specified" : patient.getGender().replace('_', ' ').toLowerCase(Locale.ENGLISH);
        gender = Character.toUpperCase(gender.charAt(0)) + gender.substring(1);
        String age = patient.getDateOfBirth() == null ? "Age not recorded"
                : Period.between(patient.getDateOfBirth(), LocalDate.now()).getYears() + " years";
        return new TreatmentCatalogResponse.PatientOption(appointment.getId(), patient.getReference(), patient.getFullName(),
                patient.getPhone(), gender + " · " + age,
                patient.getKnownAllergies() == null ? "None recorded" : patient.getKnownAllergies(),
                appointment.getDoctorName(), appointment.getDate(), appointment.getStartTime().format(TIME_FORMAT),
                appointment.getBookingSource(), appointment.getVisitReason(), appointment.getQueueNumber());
    }

    private Treatment findOwned(UUID id, ClinicStaff doctor) {
        return treatments.findByIdAndClinicIdAndDoctorStaffId(id, doctor.getClinic().getId(), doctor.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Treatment record was not found."));
    }

    private Appointment ownAppointment(UUID appointmentId, ClinicStaff doctor) {
        return appointments.findByIdAndClinicIdAndDoctorStaffId(appointmentId, doctor.getClinic().getId(), doctor.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The assigned appointment was not found."));
    }

    private ClinicStaff verifiedDoctor(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        Clinic clinic = membership.getClinic();
        if (!membership.getUser().isActive() || !clinic.isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This clinic account is disabled.");
        if (clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before managing treatments.");
        if (!"DOCTOR".equals(membership.getStaffRole()) || membership.getUser().isMustChangePassword())
            throw new ApiException(HttpStatus.FORBIDDEN, "Doctor access is required to manage consultations and prescriptions.");
        return membership;
    }

    private static String trimToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private static Map<String, TreatmentCatalogResponse.MedicationOption> medicationCatalog() {
        Map<String, TreatmentCatalogResponse.MedicationOption> catalog = new LinkedHashMap<>();
        add(catalog, "PCM500", "Paracetamol 500 mg", "tablet", "0.50", "1 tablet when required", "1 tablet once daily", "1 tablet twice daily", "1 tablet three times daily", "2 tablets three times daily");
        add(catalog, "AMOX500", "Amoxicillin 500 mg", "capsule", "1.20", "1 capsule once daily", "1 capsule twice daily", "1 capsule three times daily");
        add(catalog, "CET10", "Cetirizine 10 mg", "tablet", "0.80", "1 tablet when required", "1 tablet once daily", "1 tablet at night");
        add(catalog, "IBU400", "Ibuprofen 400 mg", "tablet", "0.90", "1 tablet when required after food", "1 tablet once daily after food", "1 tablet twice daily after food", "1 tablet three times daily after food");
        add(catalog, "OMEP20", "Omeprazole 20 mg", "capsule", "1.10", "1 capsule once daily before food", "1 capsule twice daily before food");
        add(catalog, "MET500", "Metformin 500 mg", "tablet", "0.70", "1 tablet once daily with food", "1 tablet twice daily with food", "1 tablet three times daily with food");
        add(catalog, "AZI250", "Azithromycin 250 mg", "tablet", "2.20", "1 tablet once daily", "2 tablets once daily");
        add(catalog, "SALB2", "Salbutamol 2 mg", "tablet", "0.65", "1 tablet twice daily", "1 tablet three times daily");
        add(catalog, "LOP2", "Loperamide 2 mg", "capsule", "0.75", "1 capsule when required", "1 capsule twice daily", "1 capsule three times daily");
        add(catalog, "DEXSYP", "Dextromethorphan cough syrup", "5 mL", "0.60", "5 mL three times daily", "10 mL three times daily", "10 mL at night");
        add(catalog, "ORS", "Oral rehydration salts", "sachet", "1.50", "1 sachet after each loose stool", "1 sachet once daily", "1 sachet twice daily");
        return Collections.unmodifiableMap(catalog);
    }

    private static void add(Map<String, TreatmentCatalogResponse.MedicationOption> catalog, String code,
                            String name, String unit, String price, String... dosages) {
        catalog.put(code, new TreatmentCatalogResponse.MedicationOption(code, name, unit, new BigDecimal(price), List.of(dosages)));
    }
}
