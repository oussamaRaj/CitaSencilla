package com.citafacil.entity.verification_code;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Código de 6 cifras enviado por correo. Hay como mucho uno por usuario y motivo:
 * pedir otro sustituye al anterior. Se guarda cifrado, igual que las contraseñas.
 */
@Entity
@Table(name = "verification_codes",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "purpose"}))
public class VerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CodePurpose purpose;

    @Column(name = "code_hash", nullable = false)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    // Va junto al código para que solo valga con el correo que lo recibió
    @Column(name = "new_email")
    private String newEmail;

    public VerificationCode() {
    }

    public VerificationCode(Long userId, CodePurpose purpose) {
        this.userId = userId;
        this.purpose = purpose;
    }

    // Pone un código nuevo y vuelve a empezar la cuenta de intentos
    public void renew(String codeHash, Instant expiresAt, String newEmail) {
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.attempts = 0;
        this.newEmail = newEmail;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public CodePurpose getPurpose() {
        return purpose;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getNewEmail() {
        return newEmail;
    }
}
