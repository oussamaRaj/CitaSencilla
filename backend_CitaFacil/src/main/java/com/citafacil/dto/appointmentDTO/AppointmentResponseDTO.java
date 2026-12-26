package com.citafacil.dto.appointmentDTO;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.professional.Professional;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Datos de una cita. Del cliente se muestran el nombre y, si lo ha puesto, el teléfono. Nunca el email.
 * clientId está vacío si la ha apuntado el negocio para alguien sin cuenta.
 */
public record AppointmentResponseDTO(
        Long id,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        AppointmentStatus status,
        Long clientId,
        String clientName,
        String clientPhone,
        Long businessId,
        String businessName,
        String businessAddress,
        String businessPhone,
        Long offeredServiceId,
        String offeredServiceName,
        Long professionalId,
        String professionalName
) {

    public static AppointmentResponseDTO from(Appointment appointment) {
        Professional professional = appointment.getProfessional();

        return new AppointmentResponseDTO(
                appointment.getId(),
                appointment.getAppointmentDate(),
                appointment.getStartTime(),
                appointment.getEndTime(),
                appointment.getStatus(),
                appointment.hasAccount() ? appointment.getClient().getId() : null,
                appointment.contactName(),
                appointment.contactPhone(),
                appointment.getBusiness().getId(),
                appointment.getBusiness().getName(),
                appointment.getBusiness().getAddress(),
                appointment.getBusiness().getPhone(),
                appointment.getOfferedService().getId(),
                appointment.getOfferedService().getName(),
                professional == null ? null : professional.getId(),
                professional == null ? null : professional.getName()
        );
    }
}
