package com.citafacil;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.notice.AppointmentNotice;
import com.citafacil.notice.NoticeKind;
import com.citafacil.notice.ReminderService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Avisos de las citas: quién recibe cada correo y cuándo. */
class NoticeTest extends IntegrationTest {

    @Autowired private ReminderService reminderService;

    // Los avisos salen en otro hilo: se espera a que lleguen y se comprueba que no hay más
    private List<AppointmentNotice> notices(int expected) {
        ArgumentCaptor<AppointmentNotice> notice = ArgumentCaptor.forClass(AppointmentNotice.class);
        verify(emailService, timeout(3000).times(expected)).sendAppointmentNotice(notice.capture());
        verify(emailService, after(150).times(expected)).sendAppointmentNotice(any());
        clearInvocations(emailService);
        return notice.getAllValues();
    }

    private void expect(NoticeKind kind, User to) {
        AppointmentNotice notice = notices(1).getFirst();
        assertThat(notice.kind()).isEqualTo(kind);
        assertThat(notice.to()).isEqualTo(to.getEmail());
    }

    private Appointment save(Shop shop, User client, LocalDateTime start, AppointmentStatus status) {
        return appointments.save(new Appointment(start.toLocalDate(), start.toLocalTime(),
                start.toLocalTime().plusSeconds(1), status, client, shop.business(), shop.service()));
    }

    @Test
    void eachChangeIsSentToTheOtherSide() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);

        String path = "/api/appointments/" + idOf(book(client, shop, nextMonday(), "10:00").andExpect(status().isOk()));
        assertThat(notices(2)).extracting(AppointmentNotice::kind, AppointmentNotice::to).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(NoticeKind.REQUESTED, client.getEmail()),
                org.assertj.core.groups.Tuple.tuple(NoticeKind.NEW_BOOKING, shop.owner().getEmail()));

        patch(path + "/confirm", shop.owner(), null).andExpect(status().isOk());
        expect(NoticeKind.CONFIRMED, client);
        patch(path + "/confirm", shop.owner(), null).andExpect(status().isOk());
        notices(0);

        patch(path, client, "{\"startTime\": \"11:00\"}").andExpect(status().isOk());
        expect(NoticeKind.MOVED_BY_CLIENT, shop.owner());
        patch(path, shop.owner(), "{\"startTime\": \"12:00\"}").andExpect(status().isOk());
        expect(NoticeKind.MOVED_BY_BUSINESS, client);
        patch(path, shop.owner(), "{\"startTime\": \"12:00\"}").andExpect(status().isOk());
        notices(0);

        patch(path + "/cancel", shop.owner(), null).andExpect(status().isOk());
        expect(NoticeKind.CANCELLED_BY_BUSINESS, client);
    }

    @Test
    void clientCancellationsReachTheBusiness() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        long id = idOf(book(client, shop, nextMonday(), "10:00"));
        book(client, shop, nextMonday(), "12:00");
        notices(4);

        patch("/api/appointments/" + id + "/cancel", client, null).andExpect(status().isOk());
        expect(NoticeKind.CANCELLED_BY_CLIENT, shop.owner());

        // También al eliminar la cuenta, con el nombre que tenía
        post("/api/users/" + client.getId() + "/deletion", client, "{\"currentPassword\": \"%s\"}".formatted(PASSWORD))
                .andExpect(status().isOk());
        AppointmentNotice notice = notices(1).getFirst();
        assertThat(notice.kind()).isEqualTo(NoticeKind.CANCELLED_BY_CLIENT);
        assertThat(notice.clientName()).isEqualTo("Persona de prueba");
    }

    @Test
    void nothingIsSentWhenTheBookingFailsOrIsTheirOwn() throws Exception {
        Shop shop = newShop();
        book(newUser(Role.CLIENTE), shop, nextMonday(), "03:00").andExpect(status().isBadRequest());
        book(shop.owner(), shop, nextMonday(), "10:00").andExpect(status().isOk());
        notices(0);
    }

    @Test
    void bookingWorksWhenEmailFails() throws Exception {
        doThrow(new MailSendException("sin conexión")).when(emailService).sendAppointmentNotice(any());
        book(newUser(Role.CLIENTE), newShop(), nextMonday(), "10:00").andExpect(status().isOk());
        notices(2);
    }

    @Test
    void clientCannotKeepAnAppointmentConfirmedAfterMovingIt() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        String path = "/api/appointments/" + idOf(book(client, shop, nextMonday(), "10:00"));
        patch(path + "/confirm", shop.owner(), null);

        put(path, client, """
                {"appointmentDate": "%s", "startTime": "11:00", "status": "CONFIRMED", "offeredService": {"id": %d}}
                """.formatted(nextMonday(), shop.service().getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void remindsOnceTheDayBefore() {
        Shop shop = newShop();
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        // Horas que no cruzan la medianoche, para cualquier momento en que se ejecute la prueba
        User client = newUser(Role.CLIENTE);
        save(shop, client, now.plusHours(23), AppointmentStatus.CONFIRMED);
        save(shop, newUser(Role.CLIENTE), now.plusHours(20), AppointmentStatus.CANCELLED);
        save(shop, newUser(Role.CLIENTE), now.plusHours(26), AppointmentStatus.CONFIRMED);
        save(shop, newUser(Role.CLIENTE), now.minusHours(2), AppointmentStatus.CONFIRMED);

        reminderService.sendReminders();
        expect(NoticeKind.REMINDER, client);
        reminderService.sendReminders();
        notices(0);
    }

    @Test
    void movingAnAppointmentRemindsTheNewTime() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        long id = idOf(book(client, shop, nextMonday().plusWeeks(1), "10:00"));
        Appointment appointment = appointments.findById(id).orElseThrow();
        assertThat(appointment.isReminderSent()).isFalse();
        appointment.setReminderSent(true);
        appointments.save(appointment);

        patch("/api/appointments/" + id, client, "{\"startTime\": \"11:00\"}").andExpect(status().isOk());
        assertThat(appointments.findById(id).orElseThrow().isReminderSent()).isFalse();
    }
}
