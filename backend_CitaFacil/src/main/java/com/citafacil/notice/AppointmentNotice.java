package com.citafacil.notice;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.professional.Professional;

import java.time.LocalDate;
import java.time.LocalTime;

/** Copia de los datos de la cita en el momento del aviso, para enviarlo fuera de la transacción. */
public record AppointmentNotice(
        NoticeKind kind,
        String to,
        LocalDate date,
        LocalTime time,
        String clientName,
        String clientPhone,
        String businessName,
        String businessAddress,
        String businessPhone,
        String serviceName,
        String professionalName,
        boolean pending
) {

    static AppointmentNotice from(NoticeKind kind, Appointment appointment) {
        Business business = appointment.getBusiness();
        Professional professional = appointment.getProfessional();

        return new AppointmentNotice(
                kind,
                kind.isToBusiness() ? business.getOwner().getEmail() : appointment.getClient().getEmail(),
                appointment.getAppointmentDate(),
                appointment.getStartTime(),
                appointment.contactName(),
                appointment.contactPhone(),
                business.getName(),
                business.getAddress(),
                business.getPhone(),
                appointment.getOfferedService().getName(),
                professional == null ? null : professional.getName(),
                appointment.getStatus() == AppointmentStatus.PENDING
        );
    }
}
