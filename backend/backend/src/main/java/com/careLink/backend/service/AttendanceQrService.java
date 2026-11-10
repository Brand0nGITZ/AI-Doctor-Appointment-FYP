package com.careLink.backend.service;

import com.careLink.backend.dto.AttendanceCheckInResponse;
import com.careLink.backend.dto.AttendanceQrResponse;
import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttendanceQrService {
    private static final String PREFIX = "carelink-attendance|1";
    /** The reference printed under the patient's QR, for when the camera cannot read it. */
    private static final Pattern MANUAL_CODE = Pattern.compile("^(?:CL-?)?([0-9a-f]{8})$", Pattern.CASE_INSENSITIVE);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("h:mm a");
    private final AppointmentRepository appointments;
    private final ClinicAccessService access;
    private final SecretKeySpec key;
    private final Duration checkInEarlyWindow;

    public AttendanceQrService(AppointmentRepository appointments, ClinicAccessService access,
                               @Value("${carelink.attendance-qr-secret:}") String secret,
                               @Value("${carelink.attendance-check-in-early-minutes:30}") long earlyMinutes) {
        this.appointments = appointments;
        this.access = access;
        this.key = secret == null || secret.isBlank() ? null
                : new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.checkInEarlyWindow = Duration.ofMinutes(Math.max(0, earlyMinutes));
    }

    public AttendanceQrResponse patientQr(Appointment appointment) {
        return qrState(appointment).withDetails(appointment.getPatient().getFullName(), appointment.getClinic().getName());
    }

    private AttendanceQrResponse qrState(Appointment appointment) {
        Instant validFrom = validFrom(appointment);
        Instant validUntil = validUntil(appointment);
        if (appointment.getAttendanceCheckedInAt() != null)
            return new AttendanceQrResponse("CHECKED_IN", null, validFrom, validUntil,
                    appointment.getAttendanceCheckedInAt(), "You are checked in. Please wait for the doctor to call you.");
        if ("PENDING_REVIEW".equals(appointment.getStatus()))
            return new AttendanceQrResponse("PENDING_APPROVAL", null, validFrom, validUntil, null,
                    "The attendance QR will appear after the clinic approves this appointment.");
        if (appointment.getAttendanceQrIssuedAt() == null || "REJECTED".equals(appointment.getStatus())
                || "CANCELLED".equals(appointment.getStatus()))
            return new AttendanceQrResponse("UNAVAILABLE", null, validFrom, validUntil, null,
                    "Attendance QR is unavailable for this appointment.");
        if ("COMPLETED".equals(appointment.getStatus()) || Instant.now().isAfter(validUntil))
            return new AttendanceQrResponse("EXPIRED", null, validFrom, validUntil, null,
                    "The attendance QR is no longer available because the check-in window has ended.");
        if (key == null)
            return new AttendanceQrResponse("UNAVAILABLE", null, validFrom, validUntil, null,
                    "The attendance QR is not available right now. Show your appointment reference at the clinic.");
        return new AttendanceQrResponse("AVAILABLE", payload(appointment), validFrom, validUntil, null,
                "Show this QR at the clinic from 30 minutes before your appointment until it ends. After that, it is marked as a no-show.");
    }

    @Transactional
    public AttendanceCheckInResponse checkIn(ClinicPrincipal principal, String scannedPayload) {
        ClinicStaff admin = access.verifiedAdminMembership(principal);
        String code = scannedPayload == null ? "" : scannedPayload.trim();
        Matcher manual = MANUAL_CODE.matcher(code);
        Appointment appointment = manual.matches()
                ? findByManualCode(manual.group(1), admin.getClinic().getId())
                : findBySignedQr(code, admin.getClinic().getId());
        if (appointment.getAttendanceCheckedInAt() != null)
            throw new ApiException(HttpStatus.CONFLICT, "This patient has already checked in.");
        if ("NO_SHOW".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.GONE, "This appointment was marked as a no-show because check-in closed when the slot ended.");
        if (!"WAITING".equals(appointment.getStatus()) && !"IN_CONSULTATION".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "Attendance is unavailable for the appointment's current status.");

        Instant now = Instant.now();
        Instant validFrom = validFrom(appointment);
        Instant validUntil = validUntil(appointment);
        if (now.isBefore(validFrom))
            throw new ApiException(HttpStatus.CONFLICT, "Check-in is not active yet. It opens at "
                    + displayTime(validFrom) + ".");
        if (now.isAfter(validUntil))
            throw new ApiException(HttpStatus.GONE, "Check-in has expired. It closed at "
                    + displayTime(validUntil) + ".");

        appointment.checkIn(admin.getUser(), now);
        return new AttendanceCheckInResponse(appointment.getId(), appointment.getPatient().getReference(),
                appointment.getPatient().getFullName(), appointment.getClinic().getName(), appointment.getDoctorName(),
                appointment.getDate(), appointment.getStartTime(), appointment.getEndTime(), appointment.getQueueNumber(),
                now, verificationHash(appointment), "Attendance confirmed. The patient is checked in and ready for the queue.");
    }

    private Appointment findBySignedQr(String payload, UUID clinicId) {
        ParsedToken parsed = parse(payload);
        Appointment appointment = appointments.findByIdAndClinicIdForUpdate(parsed.appointmentId(), clinicId)
                .orElseThrow(() -> invalidCode());
        if (appointment.getAttendanceQrIssuedAt() == null
                || appointment.getAttendanceQrIssuedAt().toEpochMilli() != parsed.issuedAt()
                || !validSignature(appointment, parsed.signature())) throw invalidCode();
        return appointment;
    }

    private Appointment findByManualCode(String idPrefix, UUID clinicId) {
        List<Appointment> matches = appointments.findByClinicIdAndIdPrefixForUpdate(clinicId, idPrefix.toLowerCase(Locale.ROOT) + "%");
        if (matches.isEmpty())
            throw new ApiException(HttpStatus.BAD_REQUEST, "No appointment at this clinic matches that code. Check it against the patient's app.");
        if (matches.size() > 1)
            throw new ApiException(HttpStatus.CONFLICT, "That code matches more than one appointment. Please scan the patient's QR instead.");
        Appointment appointment = matches.get(0);
        if (appointment.getAttendanceQrIssuedAt() == null)
            throw new ApiException(HttpStatus.CONFLICT, "This appointment has not been approved for check-in.");
        return appointment;
    }

    private Instant validFrom(Appointment appointment) {
        return appointment.getDate().atTime(appointment.getStartTime()).atZone(CLINIC_ZONE).toInstant()
                .minus(checkInEarlyWindow);
    }

    /** Check-in closes when the slot ends, which is when an unattended booking becomes a no-show. */
    private Instant validUntil(Appointment appointment) {
        return appointment.getDate().atTime(appointment.getEndTime()).atZone(CLINIC_ZONE).toInstant();
    }

    private String displayTime(Instant instant) {
        return instant.atZone(CLINIC_ZONE).toLocalTime().format(DISPLAY_TIME);
    }

    private String payload(Appointment appointment) {
        requireKey();
        long issuedAt = appointment.getAttendanceQrIssuedAt().toEpochMilli();
        String unsigned = PREFIX + "|" + appointment.getId() + "|" + issuedAt;
        return unsigned + "|" + signature(appointment, unsigned);
    }

    /** The HMAC-SHA256 signature the patient's QR carries, shown to staff so the two can be compared. */
    private String verificationHash(Appointment appointment) {
        if (key == null || appointment.getAttendanceQrIssuedAt() == null) return null;
        return signature(appointment, PREFIX + "|" + appointment.getId() + "|" + appointment.getAttendanceQrIssuedAt().toEpochMilli());
    }

    private boolean validSignature(Appointment appointment, String supplied) {
        String unsigned = PREFIX + "|" + appointment.getId() + "|" + appointment.getAttendanceQrIssuedAt().toEpochMilli();
        return MessageDigest.isEqual(signature(appointment, unsigned).getBytes(StandardCharsets.US_ASCII),
                supplied.getBytes(StandardCharsets.US_ASCII));
    }

    private String signature(Appointment appointment, String unsigned) {
        requireKey();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String bound = unsigned + "|" + appointment.getClinic().getId();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(bound.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Attendance QR signing failed.", exception);
        }
    }

    private ParsedToken parse(String payload) {
        if (payload == null) throw invalidCode();
        String[] parts = payload.trim().split("\\|", -1);
        try {
            if (parts.length != 5 || !"carelink-attendance".equals(parts[0]) || !"1".equals(parts[1])) throw invalidCode();
            return new ParsedToken(UUID.fromString(parts[2]), Long.parseLong(parts[3]), parts[4]);
        } catch (IllegalArgumentException exception) { throw invalidCode(); }
    }

    private void requireKey() {
        if (key == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "Attendance QR signing is not configured on the backend.");
    }

    private static ApiException invalidCode() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid attendance QR code. Ask the patient to refresh their appointment details.");
    }

    private record ParsedToken(UUID appointmentId, long issuedAt, String signature) {}
}
