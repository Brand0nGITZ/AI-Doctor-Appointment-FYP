package com.careLink.backend.repository;

import com.careLink.backend.entity.AiConsultationMessage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConsultationMessageRepository extends JpaRepository<AiConsultationMessage, Long> {
    List<AiConsultationMessage> findByConsultationIdOrderBySequenceNumberAsc(Long consultationId);

    Optional<AiConsultationMessage> findFirstByConsultationIdOrderBySequenceNumberDesc(Long consultationId);

    Optional<AiConsultationMessage> findFirstByConsultationIdAndSenderTypeOrderBySequenceNumberAsc(
            Long consultationId, String senderType);
}
