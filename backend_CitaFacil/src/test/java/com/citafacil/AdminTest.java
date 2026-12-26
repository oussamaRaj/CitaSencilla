package com.citafacil;

import com.citafacil.admin.AdminActionRepository;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.verification_code.CodePurpose;
import com.citafacil.notice.NoticeKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Lo que puede hacer el administrador, y que nadie más pueda. */
class AdminTest extends IntegrationTest {

    @Autowired private AdminActionRepository actions;

    private User admin;
    private User client;
    private Shop shop;

    @BeforeEach
    void setUp() {
        admin = newUser(Role.ADMIN);
        client = newUser(Role.CLIENTE);
        shop = newShop();
    }

    private String user(User user, String path) {
        return "/api/admin/users/" + user.getId() + path;
    }

    private User reload(User user) {
        return users.findById(user.getId()).orElseThrow();
    }

    @Test
    void onlyAdminsCanUseIt() throws Exception {
        for (User other : new User[]{client, shop.owner()}) {
            get("/api/admin/summary", other).andExpect(status().isForbidden());
            get("/api/admin/users", other).andExpect(status().isForbidden());
            get(user(client, ""), other).andExpect(status().isForbidden());
            get("/api/admin/actions", other).andExpect(status().isForbidden());
            patch(user(client, "/blocked"), other, "{\"blocked\": true, \"reason\": \"Reservas falsas repetidas\"}").andExpect(status().isForbidden());
            patch("/api/admin/businesses/" + shop.id() + "/owner", other, "{\"email\": \"%s\"}".formatted(client.getEmail()))
                    .andExpect(status().isForbidden());
        }
        get("/api/admin/users", null).andExpect(status().isUnauthorized());
    }

    @Test
    void findsPeopleByNameEmailOrPhoneWithoutSecrets() throws Exception {
        client.setName("Zoraida Única");
        client.setPhone("600987123");
        users.save(client);

        for (String search : new String[]{"zoraida", client.getEmail(), "600 987 123"}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/users")
                            .param("search", search).header("Authorization", bearer(admin)))
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(client.getId()))
                    .andExpect(content().string(not(containsString("password"))))
                    .andExpect(content().string(not(containsString("totpSecret"))));
        }
        get("/api/admin/users?search=%25%25nadie", admin).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void seesThePersonWithTheirBusinessesAndAppointments() throws Exception {
        book(client, shop, nextMonday(), "10:00").andExpect(status().isOk());

        get(user(client, ""), admin)
                .andExpect(jsonPath("$.user.email").value(client.getEmail()))
                .andExpect(jsonPath("$.appointments.length()").value(1));
        get(user(shop.owner(), ""), admin).andExpect(jsonPath("$.businesses[0].id").value(shop.id()));
        get("/api/admin/summary", admin).andExpect(status().isOk()).andExpect(jsonPath("$.clients").isNumber());
    }

    @Test
    void aBlockedPersonLosesTheSessionAndCannotLogIn() throws Exception {
        String login = "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(client.getEmail(), PASSWORD);
        get("/api/businesses", client).andExpect(status().isOk());

        patch(user(client, "/blocked"), admin, "{\"blocked\": true, \"reason\": \"Reservas falsas repetidas\"}").andExpect(jsonPath("$.blocked").value(true));
        get("/api/businesses", client).andExpect(status().isUnauthorized());
        post("/api/auth/login", null, login).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("BLOCKED"));

        patch(user(client, "/blocked"), admin, "{\"blocked\": false}").andExpect(status().isOk());
        get("/api/businesses", client).andExpect(status().isOk());
        post("/api/auth/login", null, login).andExpect(status().isOk());
    }

    @Test
    void theNewEmailMustBeConfirmedOnLogin() throws Exception {
        String email = newEmail();
        String previous = client.getEmail();

        patch(user(client, "/email"), admin, "{\"email\": \" %s \"}".formatted(email.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.emailVerified").value(false));

        verify(emailService).sendEmailChanged(previous);
        post("/api/auth/login", null, "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, PASSWORD))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.reason").value("EMAIL_CODE"));
        verify(emailService).sendCode(eq(email), eq(CodePurpose.VERIFY_EMAIL), anyString());

        post(user(client, "/verify-email"), admin, null).andExpect(jsonPath("$.emailVerified").value(true));
        post("/api/auth/login", null, "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, PASSWORD))
                .andExpect(status().isOk());

        patch(user(client, "/email"), admin, "{\"email\": \"%s\"}".formatted(shop.owner().getEmail()))
                .andExpect(status().isConflict());
    }

    @Test
    void sendsAPasswordCodeAndEndsTheWait() throws Exception {
        String bad = "{\"email\": \"%s\", \"password\": \"mala\"}".formatted(client.getEmail());
        for (int i = 0; i < 5; i++) {
            call(org.springframework.http.HttpMethod.POST, "/api/auth/login", null, bad, "10.9.9.9");
        }
        call(org.springframework.http.HttpMethod.POST, "/api/auth/login", null, bad, "10.9.9.9")
                .andExpect(status().isTooManyRequests());

        post(user(client, "/password-reset"), admin, null).andExpect(status().isOk());

        verify(emailService).sendCode(eq(client.getEmail()), eq(CodePurpose.RESET_PASSWORD), anyString());
        call(org.springframework.http.HttpMethod.POST, "/api/auth/login", null,
                bad.replace("mala", PASSWORD), "10.9.9.9").andExpect(status().isOk());
    }

    @Test
    void anAdminAccountCannotBeChangedFromHere() throws Exception {
        User other = newUser(Role.ADMIN);

        patch(user(other, "/blocked"), admin, "{\"blocked\": true, \"reason\": \"Reservas falsas repetidas\"}").andExpect(status().isBadRequest());
        patch(user(admin, "/blocked"), admin, "{\"blocked\": true, \"reason\": \"Reservas falsas repetidas\"}").andExpect(status().isBadRequest());
        patch(user(other, "/email"), admin, "{\"email\": \"%s\"}".formatted(newEmail())).andExpect(status().isBadRequest());
        post(user(other, "/erase"), admin, null).andExpect(status().isBadRequest());
        post(user(other, "/password-reset"), admin, null).andExpect(status().isBadRequest());
        assertThat(reload(other).isBlocked()).isFalse();
    }

    @Test
    void erasesAnAccountButNotAnOwners() throws Exception {
        post(user(shop.owner(), "/erase"), admin, null).andExpect(status().isBadRequest());
        post(user(client, "/erase"), admin, null).andExpect(status().isOk());

        assertThat(reload(client).getName()).isEqualTo("Cuenta eliminada");
        get("/api/businesses", client).andExpect(status().isUnauthorized());
    }

    @Test
    void givesMoreFreeTimeUnlessItIsAlreadyPaying() throws Exception {
        String path = "/api/admin/businesses/" + shop.id() + "/free-until";
        LocalDate date = LocalDate.now().plusMonths(3);

        patch(path, admin, "{\"date\": \"%s\"}".formatted(date))
                .andExpect(jsonPath("$.subscription.endsOn").value(date.toString()));
        patch(path, admin, "{\"date\": \"%s\"}".formatted(LocalDate.now().minusDays(1))).andExpect(status().isBadRequest());
        patch(path, admin, "{\"date\": \"%s\"}".formatted(LocalDate.now().plusYears(2))).andExpect(status().isBadRequest());
        patch(path, admin, "{}").andExpect(status().isBadRequest());

        var business = businesses.findById(shop.id()).orElseThrow();
        business.setBillingState(BillingState.RENEWING);
        businesses.save(business);
        patch(path, admin, "{\"date\": \"%s\"}".formatted(date)).andExpect(status().isBadRequest());
    }

    @Test
    void movesABusinessToAnotherPerson() throws Exception {
        String path = "/api/admin/businesses/" + shop.id() + "/owner";

        patch(path, admin, "{\"email\": \"nadie@prueba.test\"}").andExpect(status().isBadRequest());
        patch(path, admin, "{\"email\": \"%s\"}".formatted(client.getEmail()))
                .andExpect(jsonPath("$.ownerId").value(client.getId()));

        assertThat(reload(client).getRole()).isEqualTo(Role.BUSINESS_OWNER);
        assertThat(reload(shop.owner()).getRole()).isEqualTo(Role.CLIENTE);
        // Sin volver a entrar: el rol ya no depende de la sesión
        patch("/api/businesses/" + shop.id(), client, "{\"name\": \"Mío\"}").andExpect(status().isOk());
        patch("/api/businesses/" + shop.id(), shop.owner(), "{\"name\": \"No\"}").andExpect(status().isForbidden());
    }

    @Test
    void managesAnyBusinessAndItsAppointments() throws Exception {
        long id = idOf(book(client, shop, nextMonday(), "10:00"));

        patch("/api/businesses/" + shop.id(), admin, "{\"address\": \"Calle Nueva 1\"}").andExpect(status().isOk());
        patch("/api/offered-services/" + shop.service().getId(), admin, "{\"price\": 25}").andExpect(status().isOk());
        patch("/api/appointments/" + id, admin, "{\"startTime\": \"12:00\"}").andExpect(status().isOk());
        patch("/api/appointments/" + id + "/cancel", admin, null).andExpect(status().isOk());

        assertThat(appointments.findById(id).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        for (NoticeKind kind : new NoticeKind[]{NoticeKind.MOVED_BY_BUSINESS, NoticeKind.MOVED_BY_SUPPORT,
                NoticeKind.CANCELLED_BY_BUSINESS, NoticeKind.CANCELLED_BY_SUPPORT}) {
            verify(emailService, timeout(2000)).sendAppointmentNotice(argThat(notice -> notice.kind() == kind));
        }
    }

    @Test
    void everyChangeIsWrittenDownButNotFailuresNorOthers() throws Exception {
        long before = actions.count();

        get("/api/admin/users", admin);
        patch("/api/businesses/" + shop.id(), shop.owner(), "{\"name\": \"Del dueño\"}");
        patch("/api/businesses/" + shop.id(), admin, "{\"name\": \"\"}").andExpect(status().isBadRequest());
        put("/api/users/" + admin.getId(), admin, "{\"name\": \"Yo\"}").andExpect(status().isOk());
        assertThat(actions.count()).isEqualTo(before);

        patch("/api/businesses/" + shop.id(), admin, "{\"name\": \"Otro\"}").andExpect(status().isOk());
        post(user(client, "/erase"), admin, null).andExpect(status().isOk());
        assertThat(actions.count()).isEqualTo(before + 2);

        get("/api/admin/actions", admin)
                .andExpect(jsonPath("$[0].action").value("POST /admin/users/{id}/erase"))
                .andExpect(jsonPath("$[0].target").value("Cuenta eliminada"))
                .andExpect(jsonPath("$[1].action").value("PATCH /businesses/{id}"))
                .andExpect(jsonPath("$[1].target").value("Otro"))
                .andExpect(jsonPath("$[1].admin").value("Yo"));
    }

    @Test
    void aNewlyApprovedOwnerDoesNotNeedToLogInAgain() throws Exception {
        Shop pending = newShop(BusinessStatus.PENDING);
        User owner = pending.owner();
        owner.setRole(Role.CLIENTE);
        users.save(owner);

        patch("/api/admin/businesses/" + pending.id() + "/approve", admin, null).andExpect(status().isOk());
        patch("/api/businesses/" + pending.id(), owner, "{\"name\": \"Ya es mío\"}").andExpect(status().isOk());
    }

    // Mientras el dueño no confirma el correo que le han corregido, nadie puede registrarse encima
    @Test
    void nobodySignsUpOverAnAccountWhoseEmailWasCorrected() throws Exception {
        String email = newEmail();
        patch(user(shop.owner(), "/email"), admin, "{\"email\": \"%s\"}".formatted(email)).andExpect(status().isOk());

        post("/api/users", null, "{\"name\": \"Otra persona\", \"email\": \"%s\", \"password\": \"otra-clave-99\"}".formatted(email))
                .andExpect(status().isConflict());

        User owner = reload(shop.owner());
        assertThat(owner.getRole()).isEqualTo(Role.BUSINESS_OWNER);
        assertThat(owner.getName()).isEqualTo("Persona de prueba");
        assertThat(passwordEncoder.matches(PASSWORD, owner.getPassword())).isTrue();
    }

    // Un registro a medias sí se puede empezar de nuevo: así nadie bloquea un correo que no es suyo
    @Test
    void anUnfinishedSignUpCanStartAgain() throws Exception {
        String json = "{\"name\": \"%s\", \"email\": \"" + newEmail() + "\", \"password\": \"otra-clave-99\"}";
        post("/api/users", null, json.formatted("Primera")).andExpect(status().isOk());
        post("/api/users", null, json.formatted("Segunda")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Segunda"));
    }
}
