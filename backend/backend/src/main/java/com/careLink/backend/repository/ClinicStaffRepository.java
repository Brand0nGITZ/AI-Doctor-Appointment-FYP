package com.careLink.backend.repository;

import com.careLink.backend.entity.ClinicStaff;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClinicStaffRepository extends JpaRepository<ClinicStaff, UUID> {
    Optional<ClinicStaff> findByUserFirebaseUid(String firebaseUid);
    List<ClinicStaff> findByClinicId(UUID clinicId);
    Optional<ClinicStaff> findByIdAndClinicIdAndStaffRole(UUID id, UUID clinicId, String staffRole);
    List<ClinicStaff> findByClinicIdAndStaffRoleOrderByUserFullNameAsc(UUID clinicId, String staffRole);

    /** Every active doctor at a clinic patients can book, whether or not they have open slots. */
    @Query("""
            select s from ClinicStaff s join fetch s.user u join fetch s.clinic c
            where s.staffRole = 'DOCTOR' and u.active = true and c.active = true
              and c.verificationStatus = com.careLink.backend.entity.VerificationStatus.VERIFIED
            """)
    List<ClinicStaff> findListedDoctors();
}
