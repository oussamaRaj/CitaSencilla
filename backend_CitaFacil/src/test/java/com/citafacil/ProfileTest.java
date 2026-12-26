package com.citafacil;

import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.verification_code.CodePurpose;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** «Mi cuenta»: nombre, teléfono, correo y eliminar la cuenta. */
class ProfileTest extends IntegrationTest {

    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private final String address = "10.2.0." + ADDRESSES.incrementAndGet();

    private ResultActions send(User user, String action, String json) throws Exception {
        return call(HttpMethod.POST, "/api/users/" + user.getId() + "/" + action, user, json, address);
    }

    private ResultActions askEmailChange(User user, String password, String newEmail) throws Exception {
        return send(user, "email-code",
                "{\"currentPassword\": \"%s\", \"newEmail\": \"%s\"}".formatted(password, newEmail));
    }

    private ResultActions confirmEmail(User user, String code) throws Exception {
        return patch("/api/users/" + user.getId() + "/email", user, "{\"code\": \"%s\"}".formatted(code));
    }

    private ResultActions login(String email, String password) throws Exception {
        return call(HttpMethod.POST, "/api/auth/login", null,
                "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password), address);
    }

    private ResultActions deleteAccount(User user, String password) throws Exception {
        return send(user, "deletion", "{\"currentPassword\": \"%s\"}".formatted(password));
    }

    private String lastCode(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendCode(eq(email), eq(CodePurpose.CHANGE_EMAIL), code.capture());
        return code.getValue();
    }

    private String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test
    void nameAndPhoneCanBeChanged() throws Exception {
        User user = newUser(Role.CLIENTE);
        String path = "/api/users/" + user.getId();

        put(path, user, "{\"name\": \"  Ana Gil \", \"phone\": \"+34 600-111-222\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Gil"))
                .andExpect(jsonPath("$.phone").value("+34600111222"));

        put(path, user, "{\"name\": \" \"}").andExpect(status().isBadRequest());
        put(path, user, "{\"name\": \"Ana\", \"phone\": \"123\"}").andExpect(status().isBadRequest());
        put(path, newUser(Role.CLIENTE), "{\"name\": \"Otra\"}").andExpect(status().isForbidden());

        // El teléfono es opcional: vacío lo quita
        put(path, user, "{\"name\": \"Ana\", \"phone\": \"\"}").andExpect(status().isOk());
        assertThat(users.findById(user.getId()).orElseThrow().getPhone()).isNull();
    }

    @Test
    void emailCannotBeChangedWithoutTheCode() throws Exception {
        User user = newUser(Role.CLIENTE);

        put("/api/users/" + user.getId(), user, "{\"name\": \"Ana\", \"email\": \"%s\"}".formatted(newEmail()))
                .andExpect(status().isBadRequest());
        assertThat(users.findById(user.getId()).orElseThrow().getEmail()).isEqualTo(user.getEmail());
    }

    @Test
    void emailChangesWithTheCodeSentToTheNewAddress() throws Exception {
        User user = newUser(Role.CLIENTE);
        String email = newEmail();

        askEmailChange(user, "no-es-esta", email).andExpect(status().isBadRequest());
        verify(emailService, never()).sendCode(any(), any(), any());

        askEmailChange(user, PASSWORD, email.toUpperCase()).andExpect(status().isOk());
        String code = lastCode(email);
        confirmEmail(user, wrong(code)).andExpect(status().isBadRequest());
        login(user.getEmail(), PASSWORD).andExpect(status().isOk());

        confirmEmail(user, code).andExpect(status().isOk());
        verify(emailService).sendEmailChanged(user.getEmail());
        login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isOk());
        confirmEmail(user, code).andExpect(status().isBadRequest());
    }

    @Test
    void codeOnlyWorksForTheAddressThatReceivedIt() throws Exception {
        User user = newUser(Role.CLIENTE);
        String mine = newEmail();
        String someoneElses = newEmail();

        askEmailChange(user, PASSWORD, mine);
        String code = lastCode(mine);
        askEmailChange(user, PASSWORD, someoneElses);

        if (!code.equals(lastCode(someoneElses))) {
            confirmEmail(user, code).andExpect(status().isBadRequest());
        }
        assertThat(users.findByEmail(someoneElses)).isEmpty();
    }

    @Test
    void emailOfAnotherPersonIsRejectedButAnAbandonedSignUpIsNot() throws Exception {
        User user = newUser(Role.CLIENTE);
        askEmailChange(user, PASSWORD, newUser(Role.CLIENTE).getEmail()).andExpect(status().isConflict());
        askEmailChange(user, PASSWORD, user.getEmail()).andExpect(status().isBadRequest());
        askEmailChange(user, PASSWORD, "sin-arroba").andExpect(status().isBadRequest());

        String email = newEmail();
        call(HttpMethod.POST, "/api/users", null,
                "{\"name\": \"Nadie\", \"email\": \"%s\", \"password\": \"%s\"}".formatted(email, PASSWORD), address)
                .andExpect(status().isOk());
        askEmailChange(user, PASSWORD, email).andExpect(status().isOk());
        confirmEmail(user, lastCode(email)).andExpect(status().isOk());
        assertThat(users.findByEmail(email).orElseThrow().getId()).isEqualTo(user.getId());
    }

    @Test
    void emailStillChangesIfTheNoticeCannotBeSent() throws Exception {
        User user = newUser(Role.CLIENTE);
        String email = newEmail();
        doThrow(new MailSendException("sin conexión")).when(emailService).sendEmailChanged(any());

        askEmailChange(user, PASSWORD, email);
        confirmEmail(user, lastCode(email)).andExpect(status().isOk());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void deletingTheAccountErasesTheDataAndCancelsAppointments() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        put("/api/users/" + client.getId(), client, "{\"name\": \"Ana\", \"phone\": \"600111222\"}");
        long appointment = idOf(book(client, shop, nextMonday(), "10:00").andExpect(status().isOk()));

        // El negocio ve el teléfono para poder avisar
        get("/api/appointments/business/" + shop.id(), shop.owner())
                .andExpect(jsonPath("$[0].clientPhone").value("600111222"));

        deleteAccount(client, "no-es-esta").andExpect(status().isBadRequest());
        deleteAccount(client, PASSWORD).andExpect(status().isOk());

        login(client.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        assertThat(users.findByEmail(client.getEmail())).isEmpty();
        assertThat(appointments.findById(appointment).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        get("/api/appointments/business/" + shop.id(), shop.owner())
                .andExpect(jsonPath("$[0].clientName").value("Cuenta eliminada"))
                .andExpect(jsonPath("$[0].clientPhone").isEmpty());

        // Y el correo queda libre para volver a registrarse
        call(HttpMethod.POST, "/api/users", null,
                "{\"name\": \"Ana\", \"email\": \"%s\", \"password\": \"%s\"}".formatted(client.getEmail(), PASSWORD),
                address).andExpect(status().isOk());
    }

    @Test
    void someAccountsCannotBeDeletedHere() throws Exception {
        deleteAccount(newShop().owner(), PASSWORD).andExpect(status().isBadRequest());
        deleteAccount(newShop(BusinessStatus.PENDING).owner(), PASSWORD).andExpect(status().isBadRequest());
        deleteAccount(newUser(Role.ADMIN), PASSWORD).andExpect(status().isBadRequest());

        User user = newUser(Role.CLIENTE);
        call(HttpMethod.POST, "/api/users/" + user.getId() + "/deletion", newUser(Role.CLIENTE),
                "{\"currentPassword\": \"%s\"}".formatted(PASSWORD), address).andExpect(status().isForbidden());
        delete("/api/users/" + user.getId(), user).andExpect(status().isForbidden());
    }
}
