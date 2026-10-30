package com.careLink.backend.repository;

import com.careLink.backend.entity.ClinicStaff;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicStaffRepository extends JpaRepository<ClinicStaff, UUID> {
    Optional<ClinicStaff> findByUserFirebaseUid(String firebaseUid);
    Optional<ClinicStaff> findByIdAndClinicIdAndStaffRole(UUID id, UUID clinicId, String staffRole);
    List<ClinicStaff> findByClinicIdAndStaffRoleOrderByUserFullNameAsc(UUID clinicId, String staffRole);
}
