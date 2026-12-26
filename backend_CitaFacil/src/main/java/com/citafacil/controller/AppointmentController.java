
package com.citafacil.controller;

import com.citafacil.dto.appointmentDTO.AppointmentDTO;
import com.citafacil.dto.appointmentDTO.AppointmentResponseDTO;
import com.citafacil.entity.appointment.Appointment;
import com.citafacil.service.AppointmentService;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    // Get all appointments
    @GetMapping
    public List<AppointmentResponseDTO> getAllAppointments() {
        return appointmentService.getAllAppointments().stream()
                .map(AppointmentResponseDTO::from)
                .toList();
    }

    // Horas libres. Ejemplo: /api/appointments/available?businessId=1&serviceId=2&date=2027-01-11
    @GetMapping("/available")
    public List<LocalTime> getAvailableSlots(
            @RequestParam Long businessId,
            @RequestParam Long serviceId,
            @RequestParam LocalDate date,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(required = false) Long movingId) {
        return appointmentService.getAvailableSlots(businessId, serviceId, date, professionalId, movingId);
    }

    // Get appointment by ID
    @GetMapping("/{id}")
    public Optional<AppointmentResponseDTO> getAppointmentById(
            @PathVariable Long id) {
        return appointmentService.getAppointmentById(id)
                .map(AppointmentResponseDTO::from);
    }

    // Get appointments by client
    @GetMapping("/client/{clientId}")
    public List<AppointmentResponseDTO> getAppointmentsByClientId(
            @PathVariable Long clientId) {
        return appointmentService.getAppointmentsByClientId(clientId).stream()
                .map(AppointmentResponseDTO::from)
                .toList();
    }

    // Get appointments by business
    @GetMapping("/business/{businessId}")
    public List<AppointmentResponseDTO> getAppointmentsByBusinessId(
            @PathVariable Long businessId) {
        return appointmentService.getAppointmentsByBusinessId(businessId).stream()
                .map(AppointmentResponseDTO::from)
                .toList();
    }

    // Get appointments by date
    @GetMapping("/date/{date}")
    public List<AppointmentResponseDTO> getAppointmentsByDate(
            @PathVariable LocalDate date) {
        return appointmentService.getAppointmentsByDate(date).stream()
                .map(AppointmentResponseDTO::from)
                .toList();
    }

    // Create appointment
    @PostMapping
    public AppointmentResponseDTO createAppointment(
            @RequestBody Appointment appointment) {
        return AppointmentResponseDTO.from(appointmentService.saveAppointment(appointment));
    }

    // El negocio apunta la cita de alguien que ha llamado
    @PostMapping("/business/{businessId}")
    public AppointmentResponseDTO addByBusiness(
            @PathVariable Long businessId,
            @RequestBody AppointmentService.PhoneAppointment appointment) {
        return AppointmentResponseDTO.from(appointmentService.addByBusiness(businessId, appointment));
    }

    // Update appointment completely
    @PutMapping("/{id}")
    public AppointmentResponseDTO updateAppointment(
            @PathVariable Long id,
            @RequestBody Appointment appointment) {
        return AppointmentResponseDTO.from(appointmentService.updateAppointment(id, appointment));
    }

    // Partially update appointment
    @PatchMapping("/{id}")
    public AppointmentResponseDTO patchAppointment(
            @PathVariable Long id,
            @RequestBody AppointmentDTO dto) {
        return AppointmentResponseDTO.from(appointmentService.patchAppointment(id, dto));
    }

    // Cancel appointment
    @PatchMapping("/{id}/cancel")
    public AppointmentResponseDTO cancelAppointment(
            @PathVariable Long id) {
        return AppointmentResponseDTO.from(appointmentService.cancelAppointment(id));
    }

    // El negocio confirma la cita
    @PatchMapping("/{id}/confirm")
    public AppointmentResponseDTO confirmAppointment(
            @PathVariable Long id) {

        return AppointmentResponseDTO.from(appointmentService.confirmAppointment(id));
    }

    // El negocio marca la cita como atendida
    @PatchMapping("/{id}/complete")
    public AppointmentResponseDTO completeAppointment(
            @PathVariable Long id) {

        return AppointmentResponseDTO.from(appointmentService.completeAppointment(id));
    }

    // La persona no se presentó
    @PatchMapping("/{id}/no-show")
    public AppointmentResponseDTO markNoShow(@PathVariable Long id) {
        return AppointmentResponseDTO.from(appointmentService.markNoShow(id));
    }

    // Delete appointment
    @DeleteMapping("/{id}")
    public void deleteAppointment(@PathVariable Long id) {
        appointmentService.deleteAppointment(id);
    }
}
