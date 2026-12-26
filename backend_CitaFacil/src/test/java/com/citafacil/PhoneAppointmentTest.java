package com.citafacil;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.notice.NoticeKind;
import com.citafacil.notice.ReminderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Citas que apunta el negocio para quien llama por teléfono y no tiene cuenta. */
class PhoneAppointmentTest extends IntegrationTest {

    @Autowired private ReminderService reminderService;

    private Shop shop;
    private LocalDate monday;

    @BeforeEach
    void setUp() {
        shop = newShop();
        monday = nextMonday();
    }

    private ResultActions add(User user, String name, String phone, String time) throws Exception {
        return post("/api/appointments/business/" + shop.id(), user, """
                {"clientName": "%s", "clientPhone": "%s", "serviceId": %d, "date": "%s", "startTime": "%s"}
                """.formatted(name, phone, shop.service().getId(), monday, time));
    }

    @Test
    void itIsConfirmedAndTakesTheHour() throws Exception {
        long id = idOf(add(shop.owner(), "  Carmen Ruiz ", "600 111 222", "10:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.clientId").doesNotExist())
                .andExpect(jsonPath("$.clientName").value("Carmen Ruiz"))
                .andExpect(jsonPath("$.clientPhone").value("600111222"))
                .andExpect(jsonPath("$.endTime").value("11:00:00")));

        User client = newUser(Role.CLIENTE);
        book(client, shop, monday, "10:30").andExpect(status().isBadRequest());
        get("/api/appointments/" + id, client).andExpect(status().isBadRequest());
        get("/api/appointments/business/" + shop.id(), shop.owner()).andExpect(jsonPath("$[0].clientName").value("Carmen Ruiz"));
        get("/api/appointments/date/" + monday, shop.owner()).andExpect(jsonPath("$[0].clientName").value("Carmen Ruiz"));
        get("/api/appointments/date/" + monday, newUser(Role.ADMIN)).andExpect(jsonPath("$[*].clientName", hasItem("Carmen Ruiz")));
    }

    @Test
    void twoPeopleCanCallAtTheSameTimeOfDifferentDaysAndTheOwnerIsNotTheClient() throws Exception {
        add(shop.owner(), "Carmen", "", "10:00").andExpect(status().isOk()).andExpect(jsonPath("$.clientPhone").doesNotExist());
        add(shop.owner(), "Luis", "", "10:30").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Esa hora ya está ocupada"));
        add(shop.owner(), "Luis", "", "11:00").andExpect(status().isOk());
        get("/api/appointments/client/" + shop.owner().getId(), shop.owner()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void theBusinessMovesAndCancelsItWithoutSendingEmails() throws Exception {
        long id = idOf(add(shop.owner(), "Carmen", "", "10:00"));
        String slots = "/api/appointments/available?businessId=%d&serviceId=%d&date=%s".formatted(shop.id(), shop.service().getId(), monday);

        // Al moverla, su propio hueco no estorba
        get(slots, shop.owner()).andExpect(jsonPath("$", not(hasItem("10:30:00"))));
        get(slots + "&movingId=" + id, shop.owner()).andExpect(jsonPath("$", hasItem("10:30:00")));

        patch("/api/appointments/" + id, shop.owner(), "{\"startTime\": \"10:30\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED")).andExpect(jsonPath("$.startTime").value("10:30:00"));
        patch("/api/appointments/" + id + "/cancel", shop.owner(), null).andExpect(status().isOk());
        verify(emailService, after(300).never()).sendAppointmentNotice(any());
    }

    @Test
    void theOwnerIsToldWhenSupportCancelsIt() throws Exception {
        long id = idOf(add(shop.owner(), "Carmen", "", "10:00"));

        patch("/api/appointments/" + id + "/cancel", newUser(Role.ADMIN), null).andExpect(status().isOk());
        verify(emailService, timeout(2000)).sendAppointmentNotice(argThat(notice ->
                notice.kind() == NoticeKind.CANCELLED_BY_SUPPORT && notice.to().equals(shop.owner().getEmail())
                        && notice.clientName().equals("Carmen")));
        verify(emailService, never()).sendAppointmentNotice(argThat(notice -> notice.kind() == NoticeKind.CANCELLED_BY_BUSINESS));
    }

    @Test
    void thereIsNoReminder() throws Exception {
        long id = idOf(add(shop.owner(), "Carmen", "", "10:00"));

        assertThat(appointments.findById(id).map(Appointment::isReminderSent)).contains(true);
        reminderService.sendReminders();
        verify(emailService, after(200).never()).sendAppointmentNotice(any());
    }

    @Test
    void onlyTheBusinessCanAddThemAndWithGoodData() throws Exception {
        add(newUser(Role.CLIENTE), "Carmen", "", "10:00").andExpect(status().isBadRequest());
        add(newShop().owner(), "Carmen", "", "10:00").andExpect(status().isBadRequest());
        add(null, "Carmen", "", "10:00").andExpect(status().isUnauthorized());

        add(shop.owner(), " ", "", "10:00").andExpect(status().isBadRequest());
        add(shop.owner(), "Carmen", "123", "10:00").andExpect(status().isBadRequest());
        add(shop.owner(), "Carmen", "", "15:00").andExpect(status().isBadRequest());
        post("/api/appointments/business/" + shop.id(), shop.owner(), "{\"clientName\": \"Carmen\"}").andExpect(status().isBadRequest());

        shop.business().setTrialEndsOn(LocalDate.now().minusDays(1));
        businesses.save(shop.business());
        add(shop.owner(), "Carmen", "", "10:00").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Activa tu suscripción para añadir citas nuevas"));
    }
}
