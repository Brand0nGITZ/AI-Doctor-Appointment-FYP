package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registers the patient's phone for push notifications and stores their reminder preference. */
@Service
public class PatientNotificationService {
    private final PatientRecordRepository patients;
    private final PatientDeviceRepository devices;

    public PatientNotificationService(PatientRecordRepository patients, PatientDeviceRepository devices) {
        this.patients = patients;
        this.devices = devices;
    }

    @Transactional
    public void registerDevice(ClinicPrincipal principal, DeviceRegistrationRequest request) {
        PatientRecord patient = requirePatient(principal);
        String token = request.token().trim();
        devices.findByFcmToken(token).ifPresentOrElse(
                device -> device.assignTo(patient, request.platform()),
                () -> devices.save(new PatientDevice(patient, token, request.platform())));
    }

    @Transactional
    public void unregisterDevice(ClinicPrincipal principal, String token) {
        devices.deleteByFcmTokenAndPatientId(token.trim(), requirePatient(principal).getId());
    }

    @Transactional(readOnly = true)
    public ReminderPreferenceResponse preferences(ClinicPrincipal principal) {
        return response(requirePatient(principal));
    }

    @Transactional
    public ReminderPreferenceResponse updatePreferences(ClinicPrincipal principal, ReminderPreferenceRequest request) {
        PatientRecord patient = requirePatient(principal);
        if (request.appointmentReminders() == null && request.medicationReminders() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a reminder setting to change.");
        if (request.appointmentReminders() != null) patient.setAppointmentRemindersEnabled(request.appointmentReminders());
        if (request.medicationReminders() != null) patient.setMedicationRemindersEnabled(request.medicationReminders());
        return response(patient);
    }

    private static ReminderPreferenceResponse response(PatientRecord patient) {
        return new ReminderPreferenceResponse(patient.isAppointmentRemindersEnabled(), patient.isMedicationRemindersEnabled());
    }

    PatientRecord requirePatient(ClinicPrincipal principal) {
        if (principal == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "A valid Firebase ID token is required.");
        PatientRecord patient = patients.findByAppUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "A registered patient account is required."));
        if (!"ACTIVE".equals(patient.getAccountStatus()) || !patient.getAppUser().isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This patient account is disabled.");
        return patient;
    }
}
