package com.careLink.backend.dto;

import com.careLink.backend.entity.AppointmentSlot;
import com.careLink.backend.entity.Clinic;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record PatientClinicResponse(UUID id, String name, String phone, String address, String city, String state,
                                    String postcode, List<String> specialities, String description,
                                    String operatingHours, LocalDate nextAvailableDate, LocalTime nextAvailableTime,
                                    int availableSlotCount, String recommendedFor) {
    /** recommendedFor names the triage specialty this clinic matched, or null when not recommended. */
    public static PatientClinicResponse from(Clinic clinic, List<AppointmentSlot> slots, String recommendedFor) {
        AppointmentSlot next = slots.getFirst();
        return new PatientClinicResponse(clinic.getId(), clinic.getName(), clinic.getPhone(), clinic.getAddress(),
                clinic.getCity(), clinic.getState(), clinic.getPostcode(), clinic.getSpecialities(),
                clinic.getDescription(), clinic.getOperatingHours(), next.getDate(), next.getStartTime(), slots.size(),
                recommendedFor);
    }
}
