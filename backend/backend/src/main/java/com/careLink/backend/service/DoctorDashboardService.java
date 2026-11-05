package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.Appointment;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorDashboardService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private final ClinicAccessService access;
    private final AppointmentRepository appointments;

    public DoctorDashboardService(ClinicAccessService access, AppointmentRepository appointments) {
        this.access = access; this.appointments = appointments;
    }

    @Transactional(readOnly = true)
    public DoctorDashboardResponse dashboard(ClinicPrincipal principal, LocalDate date) {
        ClinicStaff member = access.verifiedDoctorMembership(principal, true);
        if (member.getUser().isMustChangePassword())
            throw new ApiException(HttpStatus.FORBIDDEN, "Change your temporary password before opening the doctor dashboard.");
        LocalDate selected = date == null ? LocalDate.now(CLINIC_ZONE) : date;
        List<AppointmentResponse> rows = appointments
                .findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(member.getClinic().getId(), member.getId(), selected,
                        List.of("WAITING", "IN_CONSULTATION", "COMPLETED"))
                .stream().filter(this::visibleInDoctorQueue).map(AppointmentResponse::from).toList();
        AppointmentResponse current = rows.stream().filter(a -> "IN_CONSULTATION".equals(a.status())).findFirst().orElse(null);
        return new DoctorDashboardResponse(member.getId(), member.getUser().getFullName(), member.getClinic().getName(),
                selected, rows.size(), rows.stream().filter(a -> "WAITING".equals(a.status())).count(),
                rows.stream().filter(a -> "COMPLETED".equals(a.status())).count(), current, rows);
    }

    @Transactional
    public DoctorDashboardResponse start(ClinicPrincipal principal, java.util.UUID appointmentId) {
        ClinicStaff member = access.verifiedDoctorMembership(principal, true);
        Appointment appointment = appointments.findByIdAndClinicIdAndDoctorStaffId(
                        appointmentId, member.getClinic().getId(), member.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned appointment was not found."));
        if ("ONLINE".equals(appointment.getBookingSource()) && appointment.getAttendanceCheckedInAt() == null)
            throw new ApiException(HttpStatus.CONFLICT,
                    "The patient must complete attendance check-in before consultation can start.");
        boolean anotherCurrent = appointments.findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(
                        member.getClinic().getId(), member.getId(), appointment.getDate(), List.of("IN_CONSULTATION"))
                .stream().anyMatch(current -> !current.getId().equals(appointmentId));
        if (anotherCurrent) throw new ApiException(HttpStatus.CONFLICT, "Complete the current consultation before starting another patient.");
        try { appointment.startConsultation(); }
        catch (IllegalStateException exception) { throw new ApiException(HttpStatus.CONFLICT, exception.getMessage()); }
        return dashboard(principal, appointment.getDate());
    }

    private boolean visibleInDoctorQueue(Appointment appointment) {
        return !"WAITING".equals(appointment.getStatus())
                || !"ONLINE".equals(appointment.getBookingSource())
                || appointment.getAttendanceCheckedInAt() != null;
    }
}
