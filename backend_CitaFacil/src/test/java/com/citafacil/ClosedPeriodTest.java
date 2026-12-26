package com.citafacil;

import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vacaciones y festivos: esos días nadie puede reservar, y las citas que ya había no se tocan. */
class ClosedPeriodTest extends IntegrationTest {

    private Shop shop;
    private User client;
    private LocalDate monday;

    @BeforeEach
    void setUp() {
        shop = newShop();
        client = newUser(Role.CLIENTE);
        monday = nextMonday();
    }

    private ResultActions close(User user, LocalDate first, LocalDate last) throws Exception {
        return post("/api/closed-periods/business/" + shop.id(), user, """
                {"firstDay": "%s", "lastDay": %s}
                """.formatted(first, last == null ? "null" : "\"" + last + "\""));
    }

    private ResultActions slots(LocalDate date) throws Exception {
        return get("/api/appointments/available?businessId=%d&serviceId=%d&date=%s"
                .formatted(shop.id(), shop.service().getId(), date), client);
    }

    @Test
    void nobodyCanBookOnAClosedDay() throws Exception {
        long id = idOf(close(shop.owner(), monday.minusDays(1), monday.plusDays(1)).andExpect(status().isOk()));

        slots(monday).andExpect(jsonPath("$").isEmpty());
        book(client, shop, monday, "10:00").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El negocio está cerrado ese día"));
        post("/api/appointments/business/" + shop.id(), shop.owner(), """
                {"clientName": "Carmen", "serviceId": %d, "date": "%s", "startTime": "10:00"}
                """.formatted(shop.service().getId(), monday)).andExpect(status().isBadRequest());
        book(client, shop, monday.plusWeeks(1), "10:00").andExpect(status().isOk());

        delete("/api/closed-periods/" + id, shop.owner()).andExpect(status().isOk());
        book(client, shop, monday, "10:00").andExpect(status().isOk());
    }

    @Test
    void theAppointmentsThatWereAlreadyThereStayAndCannotMoveIntoTheClosedDays() throws Exception {
        long first = idOf(book(client, shop, monday, "10:00"));
        long later = idOf(book(client, shop, monday.plusWeeks(1), "10:00"));
        close(shop.owner(), monday, null).andExpect(status().isOk()).andExpect(jsonPath("$.lastDay").value(monday.toString()));

        get("/api/appointments/" + first, client).andExpect(jsonPath("$.status").value("PENDING"));
        patch("/api/appointments/" + later, client, "{\"appointmentDate\": \"%s\"}".formatted(monday))
                .andExpect(status().isBadRequest());
        patch("/api/appointments/" + first + "/confirm", shop.owner(), null).andExpect(status().isOk());
        patch("/api/appointments/" + first + "/cancel", client, null).andExpect(status().isOk());
    }

    @Test
    void onlyItsOwnerChangesThemButWhoeverBooksSeesThem() throws Exception {
        long id = idOf(close(shop.owner(), monday, null));
        Shop other = newShop();

        get("/api/closed-periods/business/" + shop.id(), client).andExpect(jsonPath("$", hasSize(1)));
        get("/api/closed-periods/business/" + shop.id(), null).andExpect(status().isUnauthorized());
        close(client, monday.plusDays(1), null).andExpect(status().isForbidden());
        close(other.owner(), monday.plusDays(1), null).andExpect(status().isBadRequest());
        delete("/api/closed-periods/" + id, client).andExpect(status().isForbidden());
        delete("/api/closed-periods/" + id, other.owner()).andExpect(status().isBadRequest());
        get("/api/closed-periods/business/" + other.id(), client).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void theDatesHaveToMakeSense() throws Exception {
        LocalDate today = LocalDate.now();
        close(shop.owner(), today.minusDays(1), today).andExpect(status().isBadRequest());
        close(shop.owner(), monday, monday.minusDays(1)).andExpect(status().isBadRequest());
        close(shop.owner(), today.plusYears(9), null).andExpect(status().isBadRequest());
        post("/api/closed-periods/business/" + shop.id(), shop.owner(), "{}").andExpect(status().isBadRequest());

        close(shop.owner(), monday, monday.plusDays(3)).andExpect(status().isOk());
        close(shop.owner(), monday.plusDays(3), monday.plusDays(5)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Alguno de esos días ya está cerrado"));
    }
}
