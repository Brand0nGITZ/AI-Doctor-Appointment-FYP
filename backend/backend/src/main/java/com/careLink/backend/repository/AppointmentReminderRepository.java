package com.careLink.backend.repository;

import com.careLink.backend.entity.AppointmentReminder;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentReminderRepository extends JpaRepository<AppointmentReminder, UUID> {
    List<AppointmentReminder> findByAppointmentIdIn(Collection<UUID> appointmentIds);
    void deleteByAppointmentId(UUID appointmentId);
}
