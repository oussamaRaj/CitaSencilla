package com.citafacil.support;

import jakarta.persistence.*;

import java.time.Instant;

/** Un mensaje enviado desde Contacto o desde el chat. */
@Entity
@Table(name = "support_messages")
public class SupportMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Vacío si se escribió sin iniciar sesión
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, length = 80)
    private String topic;

    @Column(nullable = false, length = 80)
    private String page;

    @Column(nullable = false, length = 2000)
    private String message;

    @Column(nullable = false)
    private boolean resolved;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SupportMessage() {
    }

    public SupportMessage(Long userId, String name, String email, String topic, String page, String message) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.topic = topic;
        this.page = page;
        this.message = message;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getTopic() {
        return topic;
    }

    public String getPage() {
        return page;
    }

    public String getMessage() {
        return message;
    }

    public boolean isResolved() {
        return resolved;
    }

    public void setResolved(boolean resolved) {
        this.resolved = resolved;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
