package com.citafacil;

import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Qué se puede hacer con una cita que ya ha pasado, y a qué horas se puede pedir una. */
class AppointmentRulesTest extends IntegrationTest {

    private Shop shop;
    private User client;
    private int days;

    @BeforeEach
    void setUp() {
        shop = newShop();
        client = newUser(Role.CLIENTE);
    }

    // Cada una en un día: dos a la vez no caben
    private String past(AppointmentStatus status) {
        return "/api/appointments/" + appointments.save(new Appointment(LocalDate.now().minusDays(++days),
                LocalTime.of(10, 0), LocalTime.of(11, 0), status, client, shop.business(), shop.service())).getId();
    }

    @Test
    void aPastAppointmentIsNeitherCancelledNorConfirmedNorMoved() throws Exception {
        for (AppointmentStatus state : new AppointmentStatus[]{AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED}) {
            String path = past(state);
            patch(path + "/cancel", client, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Esta cita ya ha empezado o ha pasado"));
            patch(path + "/cancel", shop.owner(), null).andExpect(status().isBadRequest());
            patch(path + "/confirm", shop.owner(), null).andExpect(status().isBadRequest());
            patch(path, client, "{\"appointmentDate\": \"%s\"}".formatted(nextMonday())).andExpect(status().isBadRequest());
        }
        verify(emailService, after(300).never()).sendAppointmentNotice(any());
    }

    @Test
    void theBusinessNotesThatNobodyCameAndCanCorrectIt() throws Exception {
        String path = past(AppointmentStatus.CONFIRMED);

        patch(path + "/no-show", client, null).andExpect(status().isBadRequest());
        patch(path + "/no-show", newShop().owner(), null).andExpect(status().isBadRequest());
        patch(path + "/no-show", shop.owner(), null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NO_SHOW"));
        patch(path + "/complete", shop.owner(), null).andExpect(jsonPath("$.status").value("COMPLETED"));
        patch(path + "/no-show", shop.owner(), null).andExpect(jsonPath("$.status").value("NO_SHOW"));
        verify(emailService, after(300).never()).sendAppointmentNotice(any());

        patch(past(AppointmentStatus.CANCELLED) + "/no-show", shop.owner(), null).andExpect(status().isBadRequest());
        long future = idOf(book(client, shop, nextMonday(), "10:00"));
        patch("/api/appointments/" + future + "/no-show", shop.owner(), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La cita todavía no ha empezado"));
    }

    @Test
    void aFutureAppointmentIsCancelledBeforeBeingDeleted() throws Exception {
        String path = "/api/appointments/" + idOf(book(client, shop, nextMonday(), "10:00"));
        delete(path, shop.owner()).andExpect(status().isBadRequest());
        patch(path + "/cancel", shop.owner(), null).andExpect(status().isOk());
        delete(path, shop.owner()).andExpect(status().isOk());
    }

    @Test
    void aClientOnlyBooksAtTheHoursThatAreOffered() throws Exception {
        book(client, shop, nextMonday(), "10:07").andExpect(status().isBadRequest());
        book(client, shop, nextMonday(), "10:30:20").andExpect(status().isBadRequest());
        long id = idOf(book(client, shop, nextMonday(), "10:30").andExpect(status().isOk()));
        patch("/api/appointments/" + id, client, "{\"startTime\": \"12:10\"}").andExpect(status().isBadRequest());
        // El negocio la pone a la hora que quiera
        patch("/api/appointments/" + id, shop.owner(), "{\"startTime\": \"12:10\"}").andExpect(status().isOk());
    }

    @Test
    void anAppointmentDoesNotMoveToAServiceThatIsNoLongerOffered() throws Exception {
        long id = idOf(book(client, shop, nextMonday(), "10:00"));
        OfferedService old = new OfferedService("Retirado", null, 60, new BigDecimal("1.00"), shop.business());
        old.setActive(false);
        old = services.save(old);
        String json = "{\"appointmentDate\": \"%s\", \"startTime\": \"10:00\", \"offeredService\": {\"id\": %d}}";

        put("/api/appointments/" + id, client, json.formatted(nextMonday(), old.getId())).andExpect(status().isBadRequest());
        put("/api/appointments/" + id, client, json.formatted(nextMonday(), shop.service().getId())).andExpect(status().isOk());
    }

    @Test
    void aWrongYearIsNotAccepted() throws Exception {
        post("/api/appointments/business/" + shop.id(), shop.owner(), """
                {"clientName": "Carmen", "serviceId": %d, "date": "9999-01-04", "startTime": "10:00"}
                """.formatted(shop.service().getId())).andExpect(status().isBadRequest());
    }

    @Test
    void theNamesThatGoInTheEmailsHaveNoLinks() throws Exception {
        String link = "{\"name\": \"Premio en http://malo.test\"}";
        patch("/api/businesses/" + shop.id(), shop.owner(), link).andExpect(status().isBadRequest());
        patch("/api/offered-services/" + shop.service().getId(), shop.owner(), link).andExpect(status().isBadRequest());
        post("/api/professionals", shop.owner(), "{\"businessId\": %d, \"name\": \"www.malo.test\"}".formatted(shop.id()))
                .andExpect(status().isBadRequest());
        verify(emailService, never()).sendAppointmentNotice(any());
    }
}
