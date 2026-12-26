package com.citafacil;

import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.verification_code.CodePurpose;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Los fallos de la revisión de seguridad del 23 de diciembre de 2026, para que no vuelvan. */
class SecurityTest extends IntegrationTest {

    private String lastCode(String email, CodePurpose purpose) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(3000).atLeastOnce()).sendCode(eq(email), eq(purpose), code.capture());
        return code.getValue();
    }

    private int statusWith(String authorization) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/api/businesses").header("Authorization", authorization))
                .andReturn().getResponse().getStatus();
    }

    private int register(String name, String email, String password, String address) throws Exception {
        return call(HttpMethod.POST, "/api/users", null, """
                {"name": "%s", "email": "%s", "password": "%s"}""".formatted(name, email, password), address)
                .andReturn().getResponse().getStatus();
    }

    // ---------- Reservas ----------

    @Test
    void aClientCannotFillTheAgenda() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        LocalDate monday = nextMonday();
        String[] times = {"09:00", "10:00", "11:00", "12:00", "13:00"};
        long first = 0;
        for (String time : times) {
            first = idOf(book(client, shop, monday, time).andExpect(status().isOk()));
        }

        book(client, shop, monday, "16:00").andExpect(status().isBadRequest());
        // En otro negocio sí, y en este al quedar un hueco
        book(client, newShop(), monday, "16:00").andExpect(status().isOk());
        patch("/api/appointments/" + first + "/cancel", client, null).andExpect(status().isOk());
        book(client, shop, monday, "17:00").andExpect(status().isOk());
    }

    @Test
    void bookingAndCancellingInALoopIsStopped() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        for (int i = 0; i < 10; i++) {
            long id = idOf(book(client, shop, nextMonday(), "10:00").andExpect(status().isOk()));
            patch("/api/appointments/" + id + "/cancel", client, null).andExpect(status().isOk());
        }
        book(client, shop, nextMonday(), "10:00").andExpect(status().isTooManyRequests());
    }

    @Test
    void clientsCannotBookYearsAhead() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);

        book(client, shop, nextMonday().plusWeeks(30), "10:00").andExpect(status().isBadRequest());
        long id = idOf(book(client, shop, nextMonday().plusWeeks(20), "10:00").andExpect(status().isOk()));
        patch("/api/appointments/" + id, client, "{\"appointmentDate\": \"%s\"}".formatted(nextMonday().plusWeeks(40)))
                .andExpect(status().isBadRequest());
        book(shop.owner(), shop, nextMonday().plusWeeks(30), "10:00").andExpect(status().isOk());
    }

    @Test
    void anOwnerCannotCompleteAFutureAppointment() throws Exception {
        Shop shop = newShop();
        long id = idOf(book(newUser(Role.CLIENTE), shop, nextMonday(), "10:00"));

        put("/api/appointments/" + id, shop.owner(), """
                {"appointmentDate": "%s", "startTime": "10:00", "status": "COMPLETED", "offeredService": {"id": %d}}
                """.formatted(nextMonday(), shop.service().getId())).andExpect(status().isBadRequest());
    }

    // ---------- Cuentas ----------

    @Test
    void afterTheLimitNoMoreAccountsAreCreated() throws Exception {
        long before = users.count();
        int stopped = 0;
        for (int i = 0; i < 30; i++) {
            if (register("Bot", newEmail(), PASSWORD, "10.7.7.7") == 429) {
                stopped++;
            }
        }
        assertThat(stopped).isEqualTo(10);
        assertThat(users.count() - before).isEqualTo(20);
    }

    @Test
    void askingWhoIsRegisteredIsLimitedToo() throws Exception {
        String known = newUser(Role.CLIENTE).getEmail();
        for (int i = 0; i < 20; i++) {
            assertThat(register("Curioso", known, PASSWORD, "10.7.7.8")).isEqualTo(409);
        }
        assertThat(register("Curioso", known, PASSWORD, "10.7.7.8")).isEqualTo(429);
    }

    @Test
    void allTheAddressesOfAnIpv6HomeCountAsOne() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(register("Bot", newEmail(), PASSWORD, "2001:db8:1:2::" + Integer.toHexString(i + 1))).isEqualTo(200);
        }
        assertThat(register("Bot", newEmail(), PASSWORD, "2001:db8:1:2:ffff::1")).isEqualTo(429);
        assertThat(register("Bot", newEmail(), PASSWORD, "2001:db8:1:3::1")).isEqualTo(200);
    }

    @Test
    void easyPasswordsAndNamesWithLinksAreRejected() throws Exception {
        for (String password : new String[]{"12345678", "aaaaaaaa", "Password123", "qwertyuiop", "á".repeat(40)}) {
            assertThat(register("Persona", newEmail(), password, "10.7.7.9")).as(password).isEqualTo(400);
        }
        assertThat(register("Persona", "carlota.gomez@prueba.test", "Carlota.Gomez", "10.7.7.9")).isEqualTo(400);
        assertThat(register("Gana en https://malo.test", newEmail(), PASSWORD, "10.7.7.9")).isEqualTo(400);
        assertThat(register("Persona", newEmail(), PASSWORD, "10.7.7.9")).isEqualTo(200);
    }

    @Test
    void changingThePasswordClosesTheOtherSessions() throws Exception {
        User user = newUser(Role.CLIENTE);
        String other = bearer(user);
        Thread.sleep(1100);   // la fecha de una sesión no tiene fracciones de segundo

        post("/api/users/" + user.getId() + "/password-code", user, "{\"currentPassword\": \"%s\"}".formatted(PASSWORD))
                .andExpect(status().isOk());
        String token = JsonPath.read(patch("/api/users/" + user.getId() + "/password", user, """
                {"currentPassword": "%s", "newPassword": "otra-clave-buena", "code": "%s"}"""
                .formatted(PASSWORD, lastCode(user.getEmail(), CodePurpose.CHANGE_PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");

        assertThat(statusWith(other)).isEqualTo(401);
        assertThat(statusWith("Bearer " + token)).isEqualTo(200);
    }

    @Test
    void recoveringThePasswordClosesEverySessionAndNeedsALongerCode() throws Exception {
        User user = newUser(Role.CLIENTE);
        String stolen = bearer(user);
        Thread.sleep(1100);

        call(HttpMethod.POST, "/api/auth/password/forgot", null, "{\"email\": \"%s\"}".formatted(user.getEmail()), "10.7.8.1")
                .andExpect(status().isOk());
        String code = lastCode(user.getEmail(), CodePurpose.RESET_PASSWORD);
        assertThat(code).matches("\\d{8}");
        call(HttpMethod.POST, "/api/auth/password/reset", null, """
                {"email": "%s", "code": "%s", "newPassword": "otra-clave-buena"}""".formatted(user.getEmail(), code), "10.7.8.1")
                .andExpect(status().isOk());

        assertThat(statusWith(stolen)).isEqualTo(401);
        assertThat(statusWith(bearer(user))).isEqualTo(200);
    }

    @Test
    void anUnknownEmailTakesAsLongAsAKnownOne() throws Exception {
        String known = newUser(Role.CLIENTE).getEmail();
        login(known, 0);
        long existing = login(known, 1) + login(known, 2);
        long unknown = login("nadie1@prueba.test", 3) + login("nadie1@prueba.test", 4);

        assertThat(unknown).isGreaterThan(existing / 3);
    }

    private long login(String email, int i) throws Exception {
        long start = System.nanoTime();
        call(HttpMethod.POST, "/api/auth/login", null,
                "{\"email\": \"%s\", \"password\": \"no-es-esta\"}".formatted(email), "10.7.9." + i)
                .andExpect(status().isUnauthorized());
        return System.nanoTime() - start;
    }

    // ---------- Muchas peticiones a la vez ----------

    private List<Integer> allAtOnce(int people, Callable<Integer> request) throws Exception {
        CountDownLatch ready = new CountDownLatch(people);
        List<Callable<Integer>> tasks = Collections.nCopies(people, () -> {
            ready.countDown();
            ready.await();
            return request.call();
        });
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(people)) {
            for (Future<Integer> result : executor.invokeAll(tasks)) {
                statuses.add(result.get());
            }
        }
        return statuses;
    }

    @Test
    void guessingPasswordsAllAtOnceIsStoppedToo() throws Exception {
        String email = newUser(Role.CLIENTE).getEmail();
        List<Integer> statuses = allAtOnce(30, () -> call(HttpMethod.POST, "/api/auth/login", null,
                "{\"email\": \"%s\", \"password\": \"no-es-esta\"}".formatted(email), "10.7.10.1")
                .andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(code -> code == 401).hasSize(5);
        assertThat(statuses).filteredOn(code -> code == 429).hasSize(25);
    }

    @Test
    void guessingTheCurrentPasswordAllAtOnceIsStoppedToo() throws Exception {
        User user = newUser(Role.CLIENTE);
        List<Integer> statuses = allAtOnce(30, () -> post("/api/users/" + user.getId() + "/password-code", user,
                "{\"currentPassword\": \"no-es-esta\"}").andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(code -> code == 400).hasSize(5);
    }

    @Test
    void theRightPasswordDoesNotUseUpAttempts() throws Exception {
        User user = newUser(Role.CLIENTE);
        for (int i = 0; i < 12; i++) {
            call(HttpMethod.POST, "/api/auth/login", null, "{\"email\": \"%s\", \"password\": \"%s\"}"
                    .formatted(user.getEmail(), PASSWORD), "10.7.10.2").andExpect(status().isOk());
        }
    }

    @Test
    void bookingAllAtOnceDoesNotSkipTheLimit() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        Iterator<String> times = List.of("09:00", "10:00", "11:00", "12:00", "13:00", "16:00", "17:00", "18:00").iterator();
        allAtOnce(8, () -> {
            String time;
            synchronized (times) {
                time = times.next();
            }
            return book(client, shop, nextMonday(), time).andReturn().getResponse().getStatus();
        });

        assertThat(appointments.findByBusinessId(shop.id())).hasSize(5);
    }

    @Test
    void oneBusinessRequestAtATime() throws Exception {
        User user = newUser(Role.CLIENTE);
        List<Integer> statuses = allAtOnce(8, () -> post("/api/businesses", user,
                "{\"name\": \"Peluquería\", \"type\": \"HAIR_SALON\"}").andReturn().getResponse().getStatus());

        assertThat(statuses).filteredOn(code -> code == 200).hasSize(1);
    }

    // ---------- Servidor ----------

    @Test
    void pagesOnlyRunTheirOwnCode() throws Exception {
        get("/pages/login.html", null)
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"));
    }

    @Test
    void theApiDocumentationIsNotPublic() throws Exception {
        assertThat(get("/v3/api-docs", null).andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(get("/swagger-ui/index.html", null).andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void hugeOrBrokenRequestsAreRejected() throws Exception {
        post("/api/auth/login", null, "{\"email\": \"%s\"}".formatted("a".repeat(300_000)))
                .andExpect(status().isContentTooLarge());
        Shop shop = newShop();
        put("/api/working_hours/business/" + shop.id(), shop.owner(), "[null]").andExpect(status().isBadRequest());
    }
}
