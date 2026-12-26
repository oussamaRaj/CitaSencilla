package com.citafacil.entity.user;

import java.time.temporal.ChronoUnit;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;


@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(length = 20)
    private String phone;

    @JsonIgnore
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    // Vacío en las cuentas anteriores a esta comprobación, que se dan por buenas
    @JsonIgnore
    @Column(name = "email_verified")
    private Boolean emailVerified;

    // Lo bloquea el administrador: no puede entrar y su sesión deja de valer
    @JsonIgnore
    @Column(nullable = false)
    private boolean blocked;

    // Las sesiones abiertas antes ya no valen. Vacío si nunca ha hecho falta cerrarlas
    @JsonIgnore
    @Column(name = "sessions_valid_from")
    private Instant sessionsValidFrom;

    // Código de verificación del móvil. totpSecret tiene valor solo si está activado
    @JsonIgnore
    @Column(name = "totp_secret")
    private String totpSecret;

    @JsonIgnore
    @Column(name = "totp_pending_secret")
    private String totpPendingSecret;

    // Último código usado, para que no valga dos veces
    @JsonIgnore
    @Column(name = "totp_last_step")
    private Long totpLastStep;

    public User() {
    }

    public User(String name, String email, String password, Role role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getTotpSecret() {
        return totpSecret;
    }

    public void setTotpSecret(String totpSecret) {
        this.totpSecret = totpSecret;
    }

    public String getTotpPendingSecret() {
        return totpPendingSecret;
    }

    public void setTotpPendingSecret(String totpPendingSecret) {
        this.totpPendingSecret = totpPendingSecret;
    }

    public Long getTotpLastStep() {
        return totpLastStep;
    }

    public void setTotpLastStep(Long totpLastStep) {
        this.totpLastStep = totpLastStep;
    }

    @JsonIgnore
    public boolean isBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public Instant getSessionsValidFrom() {
        return sessionsValidFrom;
    }

    // Cierra todas las sesiones. Sin fracciones, porque la fecha de la sesión tampoco las tiene
    public void closeSessions() {
        sessionsValidFrom = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @JsonIgnore
    public boolean isEmailVerified() {
        return !Boolean.FALSE.equals(emailVerified);
    }

    /**
     * Un registro a medias: nunca ha podido entrar, así que se puede empezar de nuevo con ese correo.
     * Una cuenta de verdad a la que el administrador ha corregido el correo tampoco está confirmada,
     * pero se le han cerrado las sesiones: esa no se toca.
     */
    @JsonIgnore
    public boolean isUnfinishedSignUp() {
        return !isEmailVerified() && sessionsValidFrom == null;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }
}
