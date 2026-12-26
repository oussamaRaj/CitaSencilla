package com.citafacil;

import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.professional.Professional;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.working_hours.WorkingHours;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Nadie puede ver ni cambiar los datos de otro negocio o de otro cliente. */
class TenantIsolationTest extends IntegrationTest {

    private Shop mine;
    private Shop other;
    private User client;
    private long appointmentId;

    @BeforeEach
    void setUp() throws Exception {
        mine = newShop();
        other = newShop();
        client = newUser(Role.CLIENTE);
        appointmentId = idOf(book(client, mine, nextMonday(), "10:00").andExpect(status().isOk()));
    }

    @Test
    void anotherOwnerCannotChangeTheBusiness() throws Exception {
        String path = "/api/businesses/" + mine.id();

        put(path, other.owner(), "{\"name\": \"Robado\"}").andExpect(status().isBadRequest());
        patch(path, other.owner(), "{\"name\": \"Robado\"}").andExpect(status().isBadRequest());
        delete(path, other.owner()).andExpect(status().isBadRequest());

        assertThat(businesses.findById(mine.id()).orElseThrow().getName()).isEqualTo("Negocio de prueba");
    }

    @Test
    void anotherOwnerCannotChangeServices() throws Exception {
        String path = "/api/offered-services/" + mine.service().getId();

        post("/api/offered-services", other.owner(), """
                {"name": "Intruso", "price": 1, "durationMinutes": 30, "business": {"id": %d}}
                """.formatted(mine.id())).andExpect(status().isBadRequest());
        patch(path, other.owner(), "{\"price\": 0.01}").andExpect(status().isBadRequest());
        delete(path, other.owner()).andExpect(status().isBadRequest());

        assertThat(services.findById(mine.service().getId()).orElseThrow().getPrice()).isEqualByComparingTo("20.00");
        get("/api/offered-services/business/" + mine.id(), mine.owner()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void anotherOwnerCannotChangeWorkingHours() throws Exception {
        WorkingHours range = workingHours.findByBusinessId(mine.id()).getFirst();

        put("/api/working_hours/business/" + mine.id(), other.owner(), "[]").andExpect(status().isBadRequest());
        patch("/api/working_hours/" + range.getId(), other.owner(), "{\"openTime\": \"05:00\"}")
                .andExpect(status().isBadRequest());
        delete("/api/working_hours/" + range.getId(), other.owner()).andExpect(status().isBadRequest());

        assertThat(workingHours.findByBusinessId(mine.id())).hasSize(2);
    }

    @Test
    void anotherOwnerCannotChangeTheTeam() throws Exception {
        Professional ana = newProfessional(mine, "Ana");

        post("/api/professionals", other.owner(), "{\"businessId\": %d, \"name\": \"Intruso\"}".formatted(mine.id()))
                .andExpect(status().isBadRequest());
        patch("/api/professionals/" + ana.getId(), other.owner(), "{\"name\": \"Otra\"}")
                .andExpect(status().isBadRequest());
        delete("/api/professionals/" + ana.getId(), other.owner()).andExpect(status().isBadRequest());

        assertThat(professionals.findByBusinessIdAndActiveTrueOrderById(mine.id()))
                .extracting(Professional::getName).containsExactly("Ana");
    }

    @Test
    void anotherOwnerCannotSeeOrChangeAppointments() throws Exception {
        String path = "/api/appointments/" + appointmentId;

        get("/api/appointments/business/" + mine.id(), other.owner()).andExpect(status().isBadRequest());
        get(path, other.owner()).andExpect(status().isBadRequest());
        patch(path + "/confirm", other.owner(), null).andExpect(status().isBadRequest());
        patch(path + "/cancel", other.owner(), null).andExpect(status().isBadRequest());
        patch(path, other.owner(), "{\"startTime\": \"11:00\"}").andExpect(status().isBadRequest());
        delete(path, other.owner()).andExpect(status().isBadRequest());
        get("/api/appointments/date/" + nextMonday(), other.owner())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) appointmentId))));

        get(path, mine.owner()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void anotherClientCannotSeeOrCancelTheAppointment() throws Exception {
        User stranger = newUser(Role.CLIENTE);
        String path = "/api/appointments/" + appointmentId;

        get(path, stranger).andExpect(status().isBadRequest());
        patch(path + "/cancel", stranger, null).andExpect(status().isBadRequest());
        get("/api/appointments/client/" + client.getId(), stranger).andExpect(status().isBadRequest());
        get("/api/users/" + client.getId(), stranger).andExpect(status().isForbidden());

        get(path, client).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void clientCannotConfirmOrDeleteOwnAppointment() throws Exception {
        String path = "/api/appointments/" + appointmentId;

        patch(path + "/confirm", client, null).andExpect(status().isBadRequest());
        delete(path, client).andExpect(status().isBadRequest());
    }

    @Test
    void appointmentAlwaysBelongsToTheConnectedUser() throws Exception {
        User stranger = newUser(Role.CLIENTE);

        post("/api/appointments", stranger, """
                {"appointmentDate": "%s", "startTime": "12:00", "status": "CONFIRMED", "client": {"id": %d},
                 "business": {"id": %d}, "offeredService": {"id": %d}}
                """.formatted(nextMonday(), client.getId(), mine.id(), mine.service().getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(stranger.getId()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void serviceOfAnotherBusinessCannotBeBooked() throws Exception {
        book(client, new Shop(mine.owner(), mine.business(), other.service()), nextMonday(), "12:00")
                .andExpect(status().isBadRequest());
    }

    @Test
    void pendingBusinessIsHidden() throws Exception {
        Shop pending = newShop(BusinessStatus.PENDING);

        get("/api/businesses/" + pending.id(), client).andExpect(status().isBadRequest());
        get("/api/businesses", client).andExpect(jsonPath("$[*].id", not(hasItem(pending.id().intValue()))));
        book(client, pending, nextMonday(), "10:00").andExpect(status().isBadRequest());

        get("/api/businesses/" + pending.id(), pending.owner()).andExpect(status().isOk());
    }

    @Test
    void clientCannotUseOwnerOrAdminRoutes() throws Exception {
        patch("/api/businesses/" + mine.id(), client, "{\"name\": \"X\"}").andExpect(status().isForbidden());
        put("/api/working_hours/business/" + mine.id(), client, "[]").andExpect(status().isForbidden());

        for (User user : new User[]{client, mine.owner()}) {
            get("/api/users", user).andExpect(status().isForbidden());
            get("/api/appointments", user).andExpect(status().isForbidden());
            get("/api/admin/businesses", user).andExpect(status().isForbidden());
            patch("/api/admin/businesses/" + mine.id() + "/suspend", user, null).andExpect(status().isForbidden());
        }
    }

    @Test
    void nothingIsAvailableWithoutSession() throws Exception {
        for (String path : new String[]{"/api/businesses", "/api/users", "/api/admin/businesses",
                "/api/appointments/" + appointmentId, "/api/working_hours", "/api/offered-services"}) {
            get(path, null).andExpect(status().isUnauthorized());
        }
    }
}
