package com.citafacil.entity.appointment;

import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.entity.professional.Professional;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.user.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "appointments")
public class Appointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate appointmentDate;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AppointmentStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id")
    private User client;

    // Quien ha llamado por teléfono no tiene cuenta: client está vacío y solo se guarda esto
    @JsonIgnore
    @Column(name = "guest_name")
    private String guestName;

    @JsonIgnore
    @Column(name = "guest_phone")
    private String guestPhone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offeredService_id", nullable = false)
    private OfferedService offeredService;

    // Vacío en los negocios que no han dado de alta profesionales
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "professional_id")
    private Professional professional;

    // También es true si se reservó con menos de un día: no hace falta recordarla
    @JsonIgnore
    @Column(name = "reminder_sent", nullable = false)
    private boolean reminderSent;

    public Appointment() {
    }

    public Appointment(LocalDate appointmentDate, LocalTime startTime,
                       LocalTime endTime, AppointmentStatus status, User client,
                       Business business, OfferedService offeredService) {
        this.appointmentDate = appointmentDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = status;
        this.client = client;
        this.business = business;
        this.offeredService = offeredService;
    }

    public Long getId() {
        return id;
    }

    public boolean isReminderSent() {
        return reminderSent;
    }

    public void setReminderSent(boolean reminderSent) {
        this.reminderSent = reminderSent;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getAppointmentDate() {
        return appointmentDate;
    }

    public void setAppointmentDate(LocalDate appointmentDate) {
        this.appointmentDate = appointmentDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public User getClient() {
        return client;
    }

    public void setClient(User client) {
        this.client = client;
    }

    public void setGuest(String name, String phone) {
        this.guestName = name;
        this.guestPhone = phone;
    }

    public boolean hasAccount() {
        return client != null;
    }

    public boolean isOf(Long userId) {
        return client != null && client.getId().equals(userId);
    }

    public String contactName() {
        return client == null ? guestName : client.getName();
    }

    public String contactPhone() {
        return client == null ? guestPhone : client.getPhone();
    }

    public Business getBusiness() {
        return business;
    }

    public void setBusiness(Business business) {
        this.business = business;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = status;
    }

    public OfferedService getOfferedService() {
        return offeredService;
    }

    public void setOfferedService(OfferedService offeredService) {
        this.offeredService = offeredService;
    }

    public Professional getProfessional() {
        return professional;
    }

    public void setProfessional(Professional professional) {
        this.professional = professional;
    }
}
