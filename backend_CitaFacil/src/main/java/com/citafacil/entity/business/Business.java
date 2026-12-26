package com.citafacil.entity.business;

import com.citafacil.entity.user.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDate;

@Entity
@Table(name = "businesses")
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String description;

    private String address;

    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false)
    private BusinessType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BusinessStatus status = BusinessStatus.PENDING;

    // Por qué se ha rechazado o suspendido. Vacío en los demás estados
    @JsonIgnore
    @Column(name = "status_reason")
    private String statusReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    // Último día del mes gratis. Vacío hasta que se aprueba el negocio
    @JsonIgnore
    @Column(name = "trial_ends_on")
    private LocalDate trialEndsOn;

    // Último día pagado. Vacío si nunca ha pagado
    @JsonIgnore
    @Column(name = "paid_until")
    private LocalDate paidUntil;

    // Cliente de Stripe. Vacío hasta que activa la suscripción por primera vez
    @JsonIgnore
    @Column(name = "stripe_customer_id")
    private String stripeCustomerId;

    @JsonIgnore
    @Enumerated(EnumType.STRING)
    @Column(name = "billing_state", nullable = false)
    private BillingState billingState = BillingState.NONE;

    // Día del próximo cobro. Vacío si no hay ninguno previsto
    @JsonIgnore
    @Column(name = "renews_on")
    private LocalDate renewsOn;

    // Constructor vacío
    public Business() {
    }

    // Constructor
    public Business(String name, String description, String address,
                    String phone, User owner) {
        this.name = name;
        this.description = description;
        this.address = address;
        this.phone = phone;
        this.owner = owner;
    }

    // Getters y setters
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public BusinessType getType() {
        return type;
    }

    public void setType(BusinessType type) {
        this.type = type;
    }

    public BusinessStatus getStatus() {
        return status;
    }

    public void setStatus(BusinessStatus status) {
        this.status = status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public void setStatusReason(String statusReason) {
        this.statusReason = statusReason;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        this.owner = owner;
    }

    public LocalDate getTrialEndsOn() {
        return trialEndsOn;
    }

    public void setTrialEndsOn(LocalDate trialEndsOn) {
        this.trialEndsOn = trialEndsOn;
    }

    public LocalDate getPaidUntil() {
        return paidUntil;
    }

    public void setPaidUntil(LocalDate paidUntil) {
        this.paidUntil = paidUntil;
    }

    public String getStripeCustomerId() {
        return stripeCustomerId;
    }

    public void setStripeCustomerId(String stripeCustomerId) {
        this.stripeCustomerId = stripeCustomerId;
    }

    public BillingState getBillingState() {
        return billingState;
    }

    public void setBillingState(BillingState billingState) {
        this.billingState = billingState;
    }

    public LocalDate getRenewsOn() {
        return renewsOn;
    }

    public void setRenewsOn(LocalDate renewsOn) {
        this.renewsOn = renewsOn;
    }

    // Suscripción

    /** El último día cubierto, por el mes gratis o por un pago. */
    public LocalDate subscriptionEndsOn() {
        if (paidUntil == null || trialEndsOn == null) {
            return paidUntil == null ? trialEndsOn : paidUntil;
        }
        return paidUntil.isAfter(trialEndsOn) ? paidUntil : trialEndsOn;
    }

    /** Sin fecha de fin, un negocio aprobado es gratis. Devuelve null si nunca se ha aprobado. */
    public SubscriptionStatus subscriptionStatus(LocalDate today) {
        LocalDate endsOn = subscriptionEndsOn();
        if (endsOn == null) {
            return status == BusinessStatus.APPROVED || status == BusinessStatus.SUSPENDED ? SubscriptionStatus.FREE : null;
        }
        if (endsOn.isBefore(today)) {
            return SubscriptionStatus.EXPIRED;
        }
        return paidUntil != null && !paidUntil.isBefore(today)
                ? SubscriptionStatus.ACTIVE
                : SubscriptionStatus.TRIAL;
    }

    /** Un negocio publicado, gratis o con la suscripción al día, admite reservas nuevas. */
    public boolean acceptsBookings(LocalDate today) {
        LocalDate endsOn = subscriptionEndsOn();
        return status == BusinessStatus.APPROVED && (endsOn == null || !endsOn.isBefore(today));
    }
}

