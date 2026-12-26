package com.citafacil.notice;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisa por correo de lo que pasa con una cita. El correo sale cuando el cambio ya está guardado
 * y en otro hilo: si falla, la cita sigue bien y nadie espera.
 */
@Component
public class AppointmentNotifier {

    private static final Logger log = LoggerFactory.getLogger(AppointmentNotifier.class);

    private final ApplicationEventPublisher events;
    private final EmailService emailService;

    public AppointmentNotifier(ApplicationEventPublisher events, EmailService emailService) {
        this.events = events;
        this.emailService = emailService;
    }

    // Hay que llamarlo dentro de una transacción
    public void publish(NoticeKind kind, Appointment appointment) {
        // Sin cuenta no hay correo al que escribir
        if (!appointment.hasAccount() && !kind.isToBusiness()) {
            return;
        }
        // El dueño que reserva en su propio negocio ya sabe lo que ha hecho
        boolean ownBooking = appointment.isOf(appointment.getBusiness().getOwner().getId());

        if (kind == NoticeKind.REMINDER || !ownBooking) {
            events.publishEvent(AppointmentNotice.from(kind, appointment));
        }
    }

    @TransactionalEventListener
    void send(AppointmentNotice notice) {
        Thread.startVirtualThread(() -> {
            try {
                emailService.sendAppointmentNotice(notice);
            } catch (RuntimeException e) {
                log.error("No se ha podido enviar el aviso {} de una cita", notice.kind(), e);
            }
        });
    }
}
