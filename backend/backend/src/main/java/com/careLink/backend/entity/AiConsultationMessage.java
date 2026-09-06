package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ai_consultation_messages", uniqueConstraints =
        @UniqueConstraint(columnNames = {"ai_consultation_id", "sequence_number"}))
public class AiConsultationMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "message_id")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ai_consultation_id", nullable = false)
    private AiConsultation consultation;
    @Column(name = "sender_type", nullable = false, length = 20)
    private String senderType;
    @Column(name = "message_text", nullable = false, length = 4000)
    private String text;
    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiConsultationMessage() {}

    public AiConsultationMessage(AiConsultation consultation, String senderType, String text, int sequenceNumber) {
        this.consultation = consultation;
        this.senderType = senderType;
        this.text = text.trim();
        this.sequenceNumber = sequenceNumber;
        this.createdAt = Instant.now();
    }

    public String getSenderType() { return senderType; }
    public String getText() { return text; }
    public int getSequenceNumber() { return sequenceNumber; }
    public Instant getCreatedAt() { return createdAt; }
}
