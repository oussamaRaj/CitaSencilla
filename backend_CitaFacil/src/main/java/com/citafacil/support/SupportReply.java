package com.citafacil.support;

import jakarta.persistence.*;

import java.time.Instant;

/** Una respuesta ya enviada por correo. */
@Entity
@Table(name = "support_replies")
public class SupportReply {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "message_id", nullable = false)
    private Long messageId;

    @Column(nullable = false, length = 4000)
    private String text;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SupportReply() {
    }

    public SupportReply(Long messageId, String text) {
        this.messageId = messageId;
        this.text = text;
    }

    public Long getId() {
        return id;
    }

    public Long getMessageId() {
        return messageId;
    }

    public String getText() {
        return text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
