package com.careLink.backend.service;

import com.careLink.backend.dto.WaitEstimateResponse;
import com.careLink.backend.entity.Appointment;
import com.careLink.backend.repository.AppointmentRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Estimates a checked-in patient's wait from who has arrived for the same doctor and how urgent they are (P-FR15).
 * The doctor still chooses who to see next, so this only predicts that urgent patients go first.
 */
@Service
public class WaitEstimateService {
    private static final long ROUND_UP_TO_MINUTES = 5;
    private static final long MIN_MINUTES_LEFT_IN_CONSULTATION = 5;
    private static final Comparator<Appointment> BOOKED_ORDER =
            Comparator.comparing(Appointment::getStartTime).thenComparingInt(Appointment::getQueueNumber);

    private final AppointmentRepository appointments;

    public WaitEstimateService(AppointmentRepository appointments) { this.appointments = appointments; }

    /** Null unless the patient has checked in and is still waiting. */
    public WaitEstimateResponse estimate(Appointment patient) { return estimate(patient, Instant.now()); }

    WaitEstimateResponse estimate(Appointment patient, Instant now) {
        if (!"WAITING".equals(patient.getStatus()) || patient.getAttendanceCheckedInAt() == null
                || patient.getDoctorStaff() == null) return null;
        List<Appointment> ahead = appointments.findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(
                        patient.getClinic().getId(), patient.getDoctorStaff().getId(), patient.getDate(),
                        List.of("WAITING", "IN_CONSULTATION"))
                .stream().filter(other -> !other.getId().equals(patient.getId()) && isAhead(other, patient)).toList();
        long minutes = ahead.stream().mapToLong(other -> minutesLeft(other, now)).sum();
        return new WaitEstimateResponse(ahead.size(), roundedUp(minutes));
    }

    private static boolean isAhead(Appointment other, Appointment patient) {
        if ("IN_CONSULTATION".equals(other.getStatus())) return true;
        if (!hasArrived(other)) return false;
        if (isUrgent(other) != isUrgent(patient)) return isUrgent(other);
        return BOOKED_ORDER.compare(other, patient) < 0;
    }

    /** Walk-ins are at the clinic when they are registered, so only online bookings need a check-in. */
    private static boolean hasArrived(Appointment appointment) {
        return !"ONLINE".equals(appointment.getBookingSource()) || appointment.getAttendanceCheckedInAt() != null;
    }

    private static boolean isUrgent(Appointment appointment) {
        return appointment.getTriageConsultation() != null
                && "URGENT".equals(appointment.getTriageConsultation().getUrgencyLevel());
    }

    private static long minutesLeft(Appointment appointment, Instant now) {
        Duration booked = Duration.between(appointment.getStartTime(), appointment.getEndTime());
        if (!"IN_CONSULTATION".equals(appointment.getStatus())) return booked.toMinutes();
        if (appointment.getConsultationStartedAt() == null) return booked.toMinutes();
        Duration used = Duration.between(appointment.getConsultationStartedAt(), now);
        // A consultation running over its booked time still has a few minutes to go.
        return Math.max(MIN_MINUTES_LEFT_IN_CONSULTATION, booked.minus(used).toMinutes());
    }

    private static long roundedUp(long minutes) {
        return (minutes + ROUND_UP_TO_MINUTES - 1) / ROUND_UP_TO_MINUTES * ROUND_UP_TO_MINUTES;
    }
}
