package com.citafacil.admin;

import jakarta.persistence.*;

import java.time.Instant;

/** Un cambio hecho por un administrador. */
@Entity
@Table(name = "admin_actions")
public class AdminAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_id", nullable = false)
    private Long adminId;

    // Método y ruta, por ejemplo "PATCH /admin/users/{id}/email"
    @Column(nullable = false, length = 150)
    private String action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20)
    private AdminTarget targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected AdminAction() {
    }

    public AdminAction(Long adminId, String action, AdminTarget targetType, Long targetId, String detail) {
        this.adminId = adminId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detail = detail;
    }

    public Long getId() {
        return id;
    }

    public Long getAdminId() {
        return adminId;
    }

    public String getAction() {
        return action;
    }

    public AdminTarget getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
