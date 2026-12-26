package com.citafacil;

import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.verification_code.CodePurpose;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registro, códigos por correo, contraseñas, límites y aprobación de negocios. */
class AccountTest extends IntegrationTest {

    private static final AtomicInteger ADDRESSES = new AtomicInteger();

    // Cada prueba viene de una dirección distinta, para que no compartan los límites de intentos
    private final String address = "10.1.0." + ADDRESSES.incrementAndGet();

    private ResultActions send(String path, String json) throws Exception {
        return call(HttpMethod.POST, path, null, json, address);
    }

    private ResultActions login(String email, String password, String emailCode) throws Exception {
        return send("/api/auth/login", """
                {"email": "%s", "password": "%s", "emailCode": "%s"}
                """.formatted(email, password, emailCode));
    }

    private ResultActions register(String email) throws Exception {
        return send("/api/users", """
                {"name": "Nueva", "email": "%s", "password": "%s", "role": "ADMIN"}
                """.formatted(email, PASSWORD));
    }

    private String lastCode(String email, CodePurpose purpose) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(3000).atLeastOnce()).sendCode(eq(email), eq(purpose), code.capture());
        return code.getValue();
    }

    private String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test
    void newAccountNeedsTheEmailCode() throws Exception {
        String email = newEmail();

        // Pedir el rol ADMIN al registrarse no sirve de nada
        register(email).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CLIENTE"))
                .andExpect(content().string(not(containsString("password"))));
        String code = lastCode(email, CodePurpose.VERIFY_EMAIL);

        login(email, PASSWORD, "").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("EMAIL_CODE"));
        login(email, PASSWORD, wrong(code)).andExpect(status().isUnauthorized());

        String token = JsonPath.read(login(email, PASSWORD, code).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
        assertThat(token).isNotBlank();

        // Las siguientes veces ya no hace falta
        login(email, PASSWORD, "").andExpect(status().isOk());
    }

    @Test
    void codeStopsWorkingAfterFiveFailures() throws Exception {
        String email = newEmail();
        register(email);
        String code = lastCode(email, CodePurpose.VERIFY_EMAIL);

        for (int i = 0; i < 5; i++) {
            login(email, PASSWORD, wrong(code)).andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD, code).andExpect(status().isUnauthorized());
    }

    @Test
    void registeredEmailAndShortPasswordAreRejected() throws Exception {
        register(newUser(Role.CLIENTE).getEmail()).andExpect(status().isConflict());

        send("/api/users", """
                {"name": "Nueva", "email": "%s", "password": "corta"}
                """.formatted(newEmail())).andExpect(status().isBadRequest());
    }

    @Test
    void changingThePasswordNeedsTheEmailCode() throws Exception {
        User user = newUser(Role.CLIENTE);
        String path = "/api/users/" + user.getId() + "/password";
        String change = "{\"currentPassword\": \"%s\", \"newPassword\": \"clave-nueva-1\", \"code\": \"%s\"}";

        call(HttpMethod.POST, path + "-code", user, "{\"currentPassword\": \"no-es-esta\"}", address)
                .andExpect(status().isBadRequest());
        verify(emailService, never()).sendCode(any(), any(), any());

        call(HttpMethod.POST, path + "-code", user, "{\"currentPassword\": \"%s\"}".formatted(PASSWORD), address)
                .andExpect(status().isOk());
        String code = lastCode(user.getEmail(), CodePurpose.CHANGE_PASSWORD);

        patch(path, user, change.formatted(PASSWORD, wrong(code))).andExpect(status().isBadRequest());
        patch(path, newUser(Role.CLIENTE), change.formatted(PASSWORD, code)).andExpect(status().isForbidden());
        patch(path, user, change.formatted(PASSWORD, code)).andExpect(status().isOk());

        login(user.getEmail(), PASSWORD, "").andExpect(status().isUnauthorized());
        login(user.getEmail(), "clave-nueva-1", "").andExpect(status().isOk());
    }

    @Test
    void forgottenPasswordCanBeResetOnce() throws Exception {
        User user = newUser(Role.CLIENTE);
        send("/api/auth/password/forgot", "{\"email\": \"%s\"}".formatted(user.getEmail())).andExpect(status().isOk());
        String reset = "{\"email\": \"%s\", \"code\": \"%s\", \"newPassword\": \"clave-nueva-2\"}"
                .formatted(user.getEmail(), lastCode(user.getEmail(), CodePurpose.RESET_PASSWORD));

        send("/api/auth/password/reset", reset).andExpect(status().isOk());
        send("/api/auth/password/reset", reset).andExpect(status().isBadRequest());
        login(user.getEmail(), "clave-nueva-2", "").andExpect(status().isOk());
    }

    @Test
    void forgottenPasswordDoesNotRevealWhoHasAnAccount() throws Exception {
        send("/api/auth/password/forgot", "{\"email\": \"%s\"}".formatted(newEmail()))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
        verify(emailService, never()).sendCode(any(), any(), any());
    }

    @Test
    void loginIsBlockedAfterFiveFailures() throws Exception {
        User user = newUser(Role.CLIENTE);

        for (int i = 0; i < 5; i++) {
            login(user.getEmail(), "no-es-esta", "").andExpect(status().isUnauthorized());
        }
        login(user.getEmail(), PASSWORD, "").andExpect(status().isTooManyRequests());
    }

    @Test
    void onlyFiveEmailsPerAccount() throws Exception {
        String forgot = "{\"email\": \"%s\"}".formatted(newUser(Role.CLIENTE).getEmail());

        for (int i = 0; i < 5; i++) {
            send("/api/auth/password/forgot", forgot).andExpect(status().isOk());
        }
        send("/api/auth/password/forgot", forgot).andExpect(status().isTooManyRequests());
    }

    @Test
    void approvedBusinessTurnsItsClientIntoOwner() throws Exception {
        User client = newUser(Role.CLIENTE);
        User admin = newUser(Role.ADMIN);

        // El estado que mande el cliente se ignora
        long id = idOf(post("/api/businesses", client, """
                {"name": "Mi negocio", "type": "BEAUTY", "status": "APPROVED"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING")));
        String path = "/api/admin/businesses/" + id;

        patch(path + "/approve", client, null).andExpect(status().isForbidden());
        patch(path + "/approve", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        assertThat(users.findById(client.getId()).orElseThrow().getRole()).isEqualTo(Role.BUSINESS_OWNER);

        patch(path + "/suspend", admin, "{\"reason\": \"No hemos podido comprobar la dirección\"}").andExpect(status().isOk());
        assertThat(businesses.findById(id).orElseThrow().getStatus()).isEqualTo(BusinessStatus.SUSPENDED);
    }
}
