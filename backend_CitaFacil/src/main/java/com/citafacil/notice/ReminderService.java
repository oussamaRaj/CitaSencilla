package com.citafacil.notice;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.repository.AppointmentRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Cada 15 minutos busca las citas que empiezan en menos de 24 horas y recuerda cada una, una sola vez. */
@Service
public class ReminderService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentNotifier notifier;

    public ReminderService(AppointmentRepository appointmentRepository, AppointmentNotifier notifier) {
        this.appointmentRepository = appointmentRepository;
        this.notifier = notifier;
    }

    @Scheduled(initialDelayString = "${app.reminders.initial-delay:PT1M}", fixedDelayString = "PT15M")
    @Transactional
    public void sendReminders() {
        LocalDateTime now = LocalDateTime.now();

        for (Appointment appointment : appointmentRepository.findToRemind(
                now.toLocalDate(), now.toLocalDate().plusDays(1), now.toLocalTime(),
                AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED)) {

            // Si hay varios servidores, solo avisa el que consigue marcarla
            if (appointmentRepository.markReminded(appointment.getId()) == 1) {
                notifier.publish(NoticeKind.REMINDER, appointment);
            }
        }
    }
}
