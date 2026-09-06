package com.careLink.backend.repository;

import com.careLink.backend.entity.ClinicStaff;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicStaffRepository extends JpaRepository<ClinicStaff, UUID> {
    Optional<ClinicStaff> findByUserFirebaseUid(String firebaseUid);
}
