package com.careLink.backend.repository;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {
    /**
     * Whether a clinic already has this SSM number, written in any way: {@code compact} is the number in lower case
     * with only letters and digits (see SsmDocumentReader.compact), and spaces, dashes, dots and slashes in the saved
     * numbers are ignored, so "202201-054321" finds "202201054321". A rejected application does not hold the number,
     * so the clinic can apply again with corrected documents.
     */
    @Query("""
            select count(c) > 0 from Clinic c
            where lower(replace(replace(replace(replace(c.registrationNumber, ' ', ''), '-', ''), '.', ''), '/', '')) = :compact
            and c.verificationStatus <> com.careLink.backend.entity.VerificationStatus.REJECTED""")
    boolean existsByCompactRegistrationNumber(@Param("compact") String compact);

    /** As existsByCompactRegistrationNumber, but ignoring the clinic {@code clinicId} itself. */
    @Query("""
            select count(c) > 0 from Clinic c
            where lower(replace(replace(replace(replace(c.registrationNumber, ' ', ''), '-', ''), '.', ''), '/', '')) = :compact
            and c.id <> :clinicId
            and c.verificationStatus <> com.careLink.backend.entity.VerificationStatus.REJECTED""")
    boolean existsOtherByCompactRegistrationNumber(@Param("compact") String compact, @Param("clinicId") UUID clinicId);
    List<Clinic> findAllByOrderByCreatedAtDesc();
    List<Clinic> findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Clinic c where c.id = :clinicId")
    Optional<Clinic> findByIdForReview(@Param("clinicId") UUID clinicId);
}
