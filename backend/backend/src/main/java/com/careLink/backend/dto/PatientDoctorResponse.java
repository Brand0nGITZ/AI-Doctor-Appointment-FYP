package com.careLink.backend.dto;

import com.careLink.backend.entity.AppointmentSlot;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.DoctorProfile;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * recommendedFor names the triage specialty this doctor matched, or null when not recommended. distanceKm is the
 * straight-line distance from the patient, or null when either location is unknown.
 */
public record PatientDoctorResponse(UUID id, String name, String speciality, String qualification, boolean mmcVerified,
                                    ClinicSummary clinic, LocalDate nextAvailableDate, LocalTime nextAvailableTime,
                                    int availableSlotCount, String recommendedFor, Double distanceKm) {
    public record ClinicSummary(UUID id, String name, String phone, String address, String city, String state,
                                String postcode, List<String> specialities, String description, String operatingHours) {
        static ClinicSummary from(Clinic clinic) {
            return new ClinicSummary(clinic.getId(), clinic.getName(), clinic.getPhone(), clinic.getAddress(),
                    clinic.getCity(), clinic.getState(), clinic.getPostcode(), clinic.getSpecialities(),
                    clinic.getDescription(), clinic.getOperatingHours());
        }
    }

    public static PatientDoctorResponse from(ClinicStaff doctor, DoctorProfile profile, List<AppointmentSlot> openSlots,
                                             String recommendedFor, Double distanceKm) {
        boolean verified = "VERIFIED".equals(profile.getMmcVerificationStatus());
        AppointmentSlot next = openSlots.isEmpty() ? null : openSlots.getFirst();
        return new PatientDoctorResponse(doctor.getId(), doctor.getUser().getFullName(), profile.getSpeciality(),
                verified ? profile.getMmcQualification() : null, verified, ClinicSummary.from(doctor.getClinic()),
                next == null ? null : next.getDate(), next == null ? null : next.getStartTime(), openSlots.size(),
                recommendedFor, distanceKm == null ? null : Math.round(distanceKm * 10) / 10.0);
    }
}
