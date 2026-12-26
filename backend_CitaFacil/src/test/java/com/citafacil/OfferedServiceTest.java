package com.citafacil;

import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dejar de ofrecer un servicio sin perder sus citas, y los límites de sus datos. */
class OfferedServiceTest extends IntegrationTest {

    private Shop shop;
    private User client;
    private LocalDate monday;
    private String path;

    @BeforeEach
    void setUp() {
        shop = newShop();
        client = newUser(Role.CLIENTE);
        monday = nextMonday();
        path = "/api/offered-services/" + shop.service().getId();
    }

    @Test
    void withoutAppointmentsItIsDeleted() throws Exception {
        delete(path, shop.owner()).andExpect(status().isOk());
        get(path, shop.owner()).andExpect(status().isBadRequest());
    }

    @Test
    void withAppointmentsItStopsBeingOfferedButTheyStay() throws Exception {
        long id = idOf(book(client, shop, monday, "10:00"));

        delete(path, shop.owner()).andExpect(status().isOk());

        get("/api/offered-services/business/" + shop.id(), client).andExpect(jsonPath("$").isEmpty());
        get("/api/appointments/" + id, client).andExpect(jsonPath("$.offeredServiceName").value(shop.service().getName()));
        book(newUser(Role.CLIENTE), shop, monday, "12:00").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Este servicio ya no se ofrece"));

        // La cita que ya existe se puede mover, y para eso hace falta ver el servicio
        get(path, client).andExpect(status().isOk());
        patch("/api/appointments/" + id, client, "{\"startTime\": \"11:00\"}").andExpect(status().isOk());
    }

    @Test
    void badDataIsRejected() throws Exception {
        for (String bad : new String[]{
                "{\"name\": \"%s\"}".formatted("a".repeat(101)),
                "{\"description\": \"%s\"}".formatted("a".repeat(256)),
                "{\"durationMinutes\": 721}",
                "{\"price\": 100000}"}) {
            patch(path, shop.owner(), bad).andExpect(status().isBadRequest());
        }
        patch(path, shop.owner(), "{\"description\": \"Lavado incluido\", \"active\": false}").andExpect(status().isOk());
        get("/api/offered-services/business/" + shop.id(), client)
                .andExpect(jsonPath("$[0].description").value("Lavado incluido"));
    }
}
