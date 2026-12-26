package com.citafacil.service;

import java.util.stream.Collectors;
import org.springframework.mail.MailSendException;
import com.citafacil.entity.verification_code.CodePurpose;
import com.citafacil.notice.AppointmentNotice;
import com.citafacil.notice.DecisionNotice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Envía los correos: códigos, avisos de seguridad y avisos de citas. Si no se ha configurado MAIL_USERNAME, no envía nada
 * y escribe el código en la consola, para poder probar en el ordenador de desarrollo.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private static final Locale SPANISH = Locale.of("es", "ES");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", SPANISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm");

    private final JavaMailSender mailSender;
    private final String from;

    private final String appUrl;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String from,
            @Value("${app.url}") String appUrl) {
        this.appUrl = appUrl;
        this.mailSender = mailSender;
        this.from = from;
    }

    public void sendCode(String to, CodePurpose purpose, String code) {
        if (from.isBlank()) {
            log.warn("Correo sin configurar. Código para {}: {}", to, code);
            return;
        }

        String text = """
                Hola:

                Tu código para %s es:

                %s

                Caduca en %d minutos. No se lo des a nadie: CitaSencilla nunca te lo pedirá por teléfono ni por mensaje.

                Si no lo has pedido tú, no hagas nada. Sin este código no se puede hacer ningún cambio.

                CitaSencilla
                """.formatted(describe(purpose), code, VerificationCodeService.VALIDITY.toMinutes());

        send(to, code + " es tu código de CitaSencilla", text);
    }

    // Va al correo anterior
    public void sendEmailChanged(String to) {
        if (from.isBlank()) {
            log.warn("Correo sin configurar. Aviso de cambio de correo para {}", to);
            return;
        }

        send(to, "Has cambiado el correo de tu cuenta", """
                Hola:

                Tu cuenta de CitaSencilla ya usa otro correo. A partir de ahora entrarás con el nuevo.

                Si no has sido tú, responde a este mensaje cuanto antes.

                CitaSencilla
                """);
    }

    // Llega a nuestro propio buzón. Al pulsar "Responder" se escribe a la persona
    public void sendSupport(String replyTo, String who, String topic, String page, String message) {
        String text = """
                %s

                Quién: %s
                Correo: %s
                Página: %s
                """.formatted(message, clean(who), replyTo, clean(page));
        String subject = "Contacto: " + (topic.isBlank() ? "" : clean(topic) + ", ") + replyTo;

        if (from.isBlank()) {
            log.warn("Correo sin configurar. Mensaje para soporte de {}", replyTo);
            return;
        }
        send(from, subject, text, replyTo);
    }

    // Respuesta del administrador. Lleva debajo lo que escribió la persona, para que sepa de qué se habla
    public void sendSupportReply(String to, String topic, String original, String reply) {
        if (from.isBlank()) {
            // A diferencia de los demás correos, quien lo envía espera a saber si ha salido
            throw new MailSendException("Correo sin configurar");
        }
        String text = """
                %s

                CitaSencilla


                Tu mensaje:
                %s
                """.formatted(reply, original.lines().map(line -> "> " + line).collect(Collectors.joining("\n")));
        send(to, "Respuesta a tu mensaje" + (topic.isBlank() ? "" : ": " + clean(topic)), text);
    }

    // Quien avisa de un contenido tiene que saber que ha llegado
    public void sendReportReceived(String to) {
        if (from.isBlank()) {
            log.warn("Correo sin configurar. Aviso de contenido recibido de {}", to);
            return;
        }
        send(to, "Hemos recibido tu aviso", """
                Hola:

                Hemos recibido tu aviso sobre un contenido de CitaSencilla. Lo va a revisar una persona y te contaremos por correo qué hemos decidido.

                Si no has sido tú, no hagas caso a este mensaje.

                CitaSencilla
                """);
    }

    // Decisiones del administrador sobre un negocio o una cuenta
    public void sendDecision(DecisionNotice notice) {
        String business = clean(notice.business());
        String subject = switch (notice.kind()) {
            case PUBLISHED -> business + " ya está publicado";
            case REPUBLISHED -> business + " vuelve a estar publicado";
            case REJECTED -> "No hemos podido publicar " + business;
            case SUSPENDED -> "Hemos suspendido " + business;
            case BLOCKED -> "Hemos bloqueado tu cuenta";
            case UNBLOCKED -> "Ya puedes volver a entrar en tu cuenta";
        };
        String intro = switch (notice.kind()) {
            case PUBLISHED -> "Tu negocio ya aparece en CitaSencilla. Pon tus servicios y tu horario para que puedan reservarte.";
            case REPUBLISHED -> "Tu negocio vuelve a aparecer en CitaSencilla y ya puede recibir reservas.";
            case REJECTED -> "Hemos revisado tu solicitud y no podemos publicar el negocio.";
            case SUSPENDED -> "Tu negocio ha dejado de aparecer en CitaSencilla y no puede recibir reservas nuevas. "
                    + "Las citas que ya tenías siguen en pie y puedes verlas en tu panel.";
            case BLOCKED -> "No podrás entrar en tu cuenta de CitaSencilla mientras esté bloqueada.";
            case UNBLOCKED -> "Hemos desbloqueado tu cuenta de CitaSencilla.";
        };

        StringBuilder text = new StringBuilder("Hola:\n\n").append(intro).append("\n\n");
        if (notice.reason() != null) {
            text.append("Motivo:\n").append(notice.reason()).append("""


                    Lo ha decidido una persona de nuestro equipo, no un programa.

                    Si crees que es un error o ya lo has arreglado, responde a este correo y lo volveremos a mirar. También puedes acudir a los juzgados. Las reglas están aquí: %s/pages/condiciones.html#suspension

                    """.formatted(appUrl));
        }
        String page = switch (notice.kind()) {
            case PUBLISHED, REPUBLISHED, SUSPENDED -> "Tu panel: " + appUrl + "/pages/panel.html\n\n";
            case REJECTED -> "Puedes enviar otra solicitud: " + appUrl + "/pages/alta.html\n\n";
            case BLOCKED -> "";
            case UNBLOCKED -> "Entrar: " + appUrl + "/pages/login.html\n\n";
        };
        text.append(page).append("CitaSencilla\n");

        if (from.isBlank()) {
            log.warn("Correo sin configurar. Aviso para {}: {}", notice.to(), subject);
            return;
        }
        send(notice.to(), subject, text.toString());
    }

    public void sendAppointmentNotice(AppointmentNotice notice) {
        String day = DAY.format(notice.date());
        String when = day + " a las " + TIME.format(notice.time());
        String client = clean(notice.clientName());
        String business = clean(notice.businessName());

        String subject = switch (notice.kind()) {
            case REQUESTED -> "Has pedido cita en " + business;
            case NEW_BOOKING -> "Nueva cita: " + client + ", " + when;
            case CONFIRMED -> "Cita confirmada: " + when;
            case MOVED_BY_BUSINESS -> business + " ha cambiado tu cita al " + when;
            case MOVED_BY_CLIENT -> client + " ha cambiado su cita al " + when;
            case CANCELLED_BY_BUSINESS -> business + " ha cancelado tu cita";
            case CANCELLED_BY_CLIENT, CANCELLED_BY_SUPPORT -> "Cita cancelada: " + client + ", " + when;
            case MOVED_BY_SUPPORT -> "Hemos cambiado la cita de " + client + " al " + when;
            case REMINDER -> "Recuerda tu cita: " + when;
        };
        String intro = switch (notice.kind()) {
            case REQUESTED -> "La hora ya está guardada para ti. Te avisaremos cuando el negocio la confirme.";
            case NEW_BOOKING -> "Tienes una cita nueva. Confírmala en tu panel.";
            case CONFIRMED -> "El negocio ha confirmado tu cita.";
            case MOVED_BY_BUSINESS -> "El negocio ha cambiado la hora de tu cita. Esta es la nueva:";
            case MOVED_BY_CLIENT -> "Tu cliente ha cambiado la hora. Confirma la nueva en tu panel:";
            case CANCELLED_BY_BUSINESS -> "El negocio ha cancelado esta cita. Puedes reservar otra hora cuando quieras.";
            case MOVED_BY_SUPPORT -> "El equipo de CitaSencilla ha cambiado la hora de esta cita. Esta es la nueva:";
            case CANCELLED_BY_SUPPORT -> "El equipo de CitaSencilla ha cancelado esta cita. La hora vuelve a estar libre.";
            case CANCELLED_BY_CLIENT -> "Tu cliente ha cancelado esta cita. La hora vuelve a estar libre.";
            case REMINDER -> notice.pending()
                    ? "Tu cita se acerca y el negocio todavía no la ha confirmado. Si tienes dudas, llámale."
                    : "Te recordamos tu cita. Si no puedes ir, cancélala para dejar la hora libre.";
        };

        StringBuilder text = new StringBuilder("Hola:\n\n").append(intro).append("\n\n");
        addLine(text, "Cuándo", when);
        addLine(text, "Servicio", notice.serviceName());
        addLine(text, "Con", notice.professionalName());
        if (notice.kind().isToBusiness()) {
            addLine(text, "Cliente", client);
            addLine(text, "Teléfono", notice.clientPhone());
        } else {
            addLine(text, "Dónde", business);
            addLine(text, "Dirección", notice.businessAddress());
            addLine(text, "Teléfono", notice.businessPhone());
        }
        text.append('\n')
                .append(notice.kind().isToBusiness() ? "Tu panel: " : "Tus citas: ")
                .append(appUrl)
                .append(notice.kind().isToBusiness() ? "/pages/panel.html" : "/pages/citas.html")
                .append("\n\nCitaSencilla\n");

        if (from.isBlank()) {
            log.warn("Correo sin configurar. Aviso para {}: {}", notice.to(), subject);
            return;
        }
        send(notice.to(), subject, text.toString());
    }

    private void addLine(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append(label).append(": ").append(clean(value)).append('\n');
        }
    }

    // Los nombres los escriben otras personas: en una sola línea
    private String clean(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}+", " ").trim();
    }

    private void send(String to, String subject, String text) {
        send(to, subject, text, null);
    }

    private void send(String to, String subject, String text, String replyTo) {
        mailSender.send(mimeMessage -> {
            MimeMessageHelper message = new MimeMessageHelper(mimeMessage, "UTF-8");
            message.setFrom(from, "CitaSencilla");
            message.setTo(to);
            if (replyTo != null) {
                message.setReplyTo(replyTo);
            }
            message.setSubject(subject);
            message.setText(text);
        });
    }

    private String describe(CodePurpose purpose) {
        return switch (purpose) {
            case VERIFY_EMAIL -> "confirmar tu correo";
            case CHANGE_PASSWORD -> "cambiar tu contraseña";
            case RESET_PASSWORD -> "poner una contraseña nueva";
            case CHANGE_EMAIL -> "usar este correo en tu cuenta";
        };
    }
}
