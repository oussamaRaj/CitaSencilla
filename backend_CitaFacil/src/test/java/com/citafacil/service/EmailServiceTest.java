package com.citafacil.service;

import com.citafacil.notice.AppointmentNotice;
import com.citafacil.notice.DecisionNotice;
import com.citafacil.notice.NoticeKind;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessagePreparator;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Texto de los correos de las citas. No envía nada. */
class EmailServiceTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final EmailService service = new EmailService(sender, "hola@prueba.test", "https://prueba.test");

    private MimeMessage send(NoticeKind kind, String clientName, String phone) throws Exception {
        service.sendAppointmentNotice(new AppointmentNotice(kind, "ana@prueba.test", LocalDate.of(2027, 1, 11),
                LocalTime.of(9, 30), clientName, phone, "Peluquería Nuria", "Calle Mayor 12", null,
                "Corte", "Marcos", false));
        return sent();
    }

    private MimeMessage sent() throws Exception {
        ArgumentCaptor<MimeMessagePreparator> preparator = ArgumentCaptor.forClass(MimeMessagePreparator.class);
        verify(sender).send(preparator.capture());
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        preparator.getValue().prepare(message);
        return message;
    }

    @Test
    void clientSeesWhenAndWhere() throws Exception {
        MimeMessage message = send(NoticeKind.CONFIRMED, "Ana", null);

        assertThat(message.getSubject()).isEqualTo("Cita confirmada: lunes 11 de enero a las 9:30");
        assertThat(message.getContent().toString())
                .contains("Servicio: Corte", "Con: Marcos", "Dónde: Peluquería Nuria", "Dirección: Calle Mayor 12",
                        "https://prueba.test/pages/citas.html")
                .doesNotContain("Teléfono", "null");
    }

    @Test
    void businessSeesTheClientInOneLine() throws Exception {
        MimeMessage message = send(NoticeKind.NEW_BOOKING, "Ana\r\nBcc: otra@prueba.test", "600111222");

        assertThat(message.getSubject()).isEqualTo("Nueva cita: Ana Bcc: otra@prueba.test, lunes 11 de enero a las 9:30");
        assertThat(message.getAllRecipients()).hasSize(1);
        assertThat(message.getContent().toString()).contains("Teléfono: 600111222", "/pages/panel.html");
    }

    @ParameterizedTest
    @EnumSource(NoticeKind.class)
    void everyNoticeHasText(NoticeKind kind) throws Exception {
        MimeMessage message = send(kind, "Ana", null);
        System.out.println("CORREO " + message.getSubject() + "\n" + message.getContent());
        assertThat(message.getContent().toString()).contains("lunes 11 de enero a las 9:30").doesNotContain("null");
    }

    @Test
    void aSuspensionCarriesTheReasonAndHowToAnswer() throws Exception {
        service.sendDecision(new DecisionNotice(DecisionNotice.Kind.SUSPENDED, "ana@prueba.test", "Peluquería Nuria", "El teléfono no es suyo"));

        MimeMessage message = sent();
        assertThat(message.getSubject()).isEqualTo("Hemos suspendido Peluquería Nuria");
        assertThat(message.getContent().toString())
                .contains("Motivo:\nEl teléfono no es suyo\n", "responde a este correo", "/pages/condiciones.html#suspension", "/pages/panel.html")
                .doesNotContain("null");
    }

    @Test
    void goodNewsHasNoReason() throws Exception {
        service.sendDecision(new DecisionNotice(DecisionNotice.Kind.PUBLISHED, "ana@prueba.test", "Peluquería Nuria", null));

        assertThat(sent().getContent().toString()).doesNotContain("Motivo", "null");
    }
}
