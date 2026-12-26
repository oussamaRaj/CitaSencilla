package com.citafacil.dto.appointmentDTO;

import com.citafacil.entity.appointment.AppointmentStatus;

import java.time.LocalDate;
import java.time.LocalTime;

public class AppointmentDTO {

    private LocalDate appointmentDate;
    private LocalTime startTime;

    public AppointmentDTO() {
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

}
