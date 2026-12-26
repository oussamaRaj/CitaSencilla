package com.citafacil;

import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.professional.Professional;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reservas: horario, horas ocupadas, equipo y estados. El servicio dura 60 minutos. */
class AppointmentTest extends IntegrationTest {

    private Shop shop;
    private User client;
    private LocalDate monday;

    @BeforeEach
    void setUp() {
        shop = newShop();
        client = newUser(Role.CLIENTE);
        monday = nextMonday();
    }

    private String slotsPath() {
        return "/api/appointments/available?businessId=%d&serviceId=%d&date=%s"
                .formatted(shop.id(), shop.service().getId(), monday);
    }

    @Test
    void slotsFollowTheWorkingHoursAndSkipTheBreak() throws Exception {
        get(slotsPath(), client).andExpect(status().isOk()).andExpect(jsonPath("$", contains(
                "09:00:00", "09:30:00", "10:00:00", "10:30:00", "11:00:00", "11:30:00", "12:00:00", "12:30:00",
                "13:00:00", "16:00:00", "16:30:00", "17:00:00", "17:30:00", "18:00:00", "18:30:00", "19:00:00")));
    }

    @Test
    void bookedTimeCannotBeBookedAgain() throws Exception {
        book(client, shop, monday, "10:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.endTime").value("11:00:00"));

        User second = newUser(Role.CLIENTE);
        for (String time : new String[]{"09:30", "10:00", "10:30"}) {
            book(second, shop, monday, time).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Esa hora ya está ocupada"));
        }
        get(slotsPath(), second).andExpect(jsonPath("$", not(hasItem("10:30:00"))));

        // Justo antes y justo después sí
        book(second, shop, monday, "09:00").andExpect(status().isOk());
        book(second, shop, monday, "11:00").andExpect(status().isOk());
    }

    @Test
    void onlyOneOfManySimultaneousBookingsWins() throws Exception {
        int people = 8;
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            User person = newUser(Role.CLIENTE);
            tasks.add(() -> book(person, shop, monday, "12:00").andReturn().getResponse().getStatus());
        }

        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(people)) {
            for (Future<Integer> result : executor.invokeAll(tasks)) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).filteredOn(code -> code == 200).hasSize(1);
        assertThat(statuses).allMatch(code -> code == 200 || code == 400 || code == 409);
        assertThat(appointments.findByBusinessId(shop.id())).hasSize(1);
    }

    @Test
    void timesOutsideTheWorkingHoursAreRejected() throws Exception {
        for (String time : new String[]{"08:30", "13:30", "14:30", "19:30", "23:30"}) {
            book(client, shop, monday, time).andExpect(status().isBadRequest());
        }
        book(client, shop, monday.plusDays(1), "10:00").andExpect(status().isBadRequest());
        book(client, shop, monday.minusWeeks(2), "10:00").andExpect(status().isBadRequest());
    }

    @Test
    void sameClientCannotBeInTwoPlacesAtOnce() throws Exception {
        book(client, shop, monday, "10:00").andExpect(status().isOk());
        book(client, newShop(), monday, "10:30").andExpect(status().isBadRequest());
    }

    @Test
    void eachProfessionalHasTheirOwnAgenda() throws Exception {
        Professional ana = newProfessional(shop, "Ana");
        Professional luis = newProfessional(shop, "Luis");

        book(client, shop, monday, "10:00", ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.professionalName").value("Ana"));
        book(newUser(Role.CLIENTE), shop, monday, "10:00", ana).andExpect(status().isBadRequest());

        // Sin elegir a nadie, se asigna a quien está libre
        book(newUser(Role.CLIENTE), shop, monday, "10:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.professionalId").value(luis.getId()));
        book(newUser(Role.CLIENTE), shop, monday, "10:00").andExpect(status().isBadRequest());
    }

    @Test
    void professionalOfAnotherBusinessIsRejected() throws Exception {
        newProfessional(shop, "Ana");
        Professional stranger = newProfessional(newShop(), "Eva");

        book(client, shop, monday, "10:00", stranger).andExpect(status().isBadRequest());
    }

    @Test
    void cancelledTimeIsFreeAgain() throws Exception {
        String path = "/api/appointments/" + idOf(book(client, shop, monday, "10:00"));

        patch(path + "/cancel", client, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        patch(path + "/confirm", shop.owner(), null).andExpect(status().isBadRequest());
        book(newUser(Role.CLIENTE), shop, monday, "10:00").andExpect(status().isOk());
    }

    @Test
    void movedByTheClientMustBeConfirmedAgain() throws Exception {
        String path = "/api/appointments/" + idOf(book(client, shop, monday, "10:00"));

        patch(path + "/confirm", shop.owner(), null).andExpect(jsonPath("$.status").value("CONFIRMED"));
        patch(path, client, "{\"startTime\": \"17:00\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("17:00:00"))
                .andExpect(jsonPath("$.endTime").value("18:00:00"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void futureAppointmentCannotBeCompleted() throws Exception {
        long id = idOf(book(client, shop, monday, "10:00"));

        patch("/api/appointments/" + id + "/complete", shop.owner(), null).andExpect(status().isBadRequest());
        assertThat(appointments.findById(id).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.PENDING);
    }

    @Test
    void overlappingWorkingHoursAreRejected() throws Exception {
        put("/api/working_hours/business/" + shop.id(), shop.owner(), """
                [{"dayOfWeek": "MONDAY", "openTime": "09:00", "closeTime": "14:00"},
                 {"dayOfWeek": "MONDAY", "openTime": "13:00", "closeTime": "18:00"}]
                """).andExpect(status().isBadRequest());

        assertThat(workingHours.findByBusinessId(shop.id())).hasSize(2);
    }

    @Test
    void theClientSeesWhereToGoAndWhoToCall() throws Exception {
        shop.business().setAddress("Calle Mayor 12, Murcia");
        shop.business().setPhone("968 111 222");
        businesses.save(shop.business());
        book(client, shop, monday, "10:00").andExpect(status().isOk());

        get("/api/appointments/client/" + client.getId(), client)
                .andExpect(jsonPath("$[0].businessAddress").value("Calle Mayor 12, Murcia"))
                .andExpect(jsonPath("$[0].businessPhone").value("968 111 222"));
    }
}
