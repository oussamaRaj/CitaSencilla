package com.citafacil;

import org.springframework.mail.MailSendException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import com.jayway.jsonpath.JsonPath;
import com.citafacil.support.SupportService;
import com.citafacil.support.SupportMessageRepository;
import com.citafacil.support.SupportMessage;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SupportTest extends IntegrationTest {

    @Autowired private SupportMessageRepository messages;
    @Autowired private SupportService supportService;
    @Autowired private JdbcTemplate jdbc;

    private int send(User user, String json, String address) throws Exception {
        return call(HttpMethod.POST, "/api/support", user, json, address).andReturn().getResponse().getStatus();
    }

    @Test
    void withASessionTheReplyGoesToTheAccountAndNotToTheWrittenEmail() throws Exception {
        User user = newUser(Role.CLIENTE);

        call(HttpMethod.POST, "/api/support", user,
                "{\"email\": \"otra@prueba.test\", \"message\": \"No puedo cambiar mi cita\", \"page\": \"citas.html\"}", "10.6.0.1")
                .andExpect(status().isOk());

        verify(emailService).sendSupport(eq(user.getEmail()), contains("usuario " + user.getId()),
                eq(""), eq("citas.html"), eq("No puedo cambiar mi cita"));
    }

    @Test
    void withoutASessionItSaysTheEmailIsNotChecked() throws Exception {
        String json = "{\"name\": \"Ana\", \"topic\": \"Una cita\", \"email\": \" Ana@Prueba.test \", \"message\": \"No me llega el código\"}";
        assertThat(send(null, json, "10.6.0.2")).isEqualTo(200);
        verify(emailService).sendSupport(eq("ana@prueba.test"), startsWith("Ana, sin iniciar sesión"), eq("Una cita"), eq(""), anyString());
    }

    @Test
    void badOrTooManyMessagesAreStopped() throws Exception {
        String good = "{\"email\": \"ana@prueba.test\", \"message\": \"Un mensaje normal\"}";

        for (String bad : new String[]{
                "{\"email\": \"ana@prueba.test\", \"message\": \"corto\"}",
                "{\"email\": \"ana@prueba.test\\nBcc: x@prueba.test\", \"message\": \"Un mensaje normal\"}",
                "{\"message\": \"Un mensaje sin correo\"}",
                "{\"email\": \"ana@prueba.test\", \"message\": \"%s\"}".formatted("a".repeat(2001))}) {
            assertThat(send(null, bad, "10.6.0.3")).isEqualTo(400);
        }
        for (int i = 0; i < 5; i++) {
            assertThat(send(null, good, "10.6.0.3")).isEqualTo(200);
        }
        assertThat(send(null, good, "10.6.0.3")).isEqualTo(429);
        verify(emailService, times(5)).sendSupport(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theAdminSeesItEvenIfTheEmailFailsAndResolvesIt() throws Exception {
        doThrow(new MailSendException("sin conexión")).when(emailService)
                .sendSupport(anyString(), anyString(), anyString(), anyString(), anyString());
        User user = newUser(Role.CLIENTE);
        User admin = newUser(Role.ADMIN);
        assertThat(send(user, "{\"topic\": \"Mi cuenta\", \"message\": \"Mensaje con el correo caído\"}", "10.6.0.4")).isEqualTo(200);

        String list = get("/api/admin/messages", admin).andExpect(jsonPath("$[0].email").value(user.getEmail()))
                .andExpect(jsonPath("$[0].userId").value(user.getId()))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(list, "$[0].id");
        int pending = JsonPath.read(get("/api/admin/summary", admin).andReturn().getResponse().getContentAsString(), "$.pendingMessages");

        get("/api/admin/messages", user).andExpect(status().isForbidden());
        patch("/api/admin/messages/" + id + "/resolved", user, "{\"resolved\": true}").andExpect(status().isForbidden());
        patch("/api/admin/messages/" + id + "/resolved", admin, "{\"resolved\": true}").andExpect(status().isOk());

        get("/api/admin/messages?resolved=true", admin).andExpect(jsonPath("$[0].id").value(id));
        get("/api/admin/summary", admin).andExpect(jsonPath("$.pendingMessages").value(pending - 1));
    }

    @Test
    void messagesAreDeletedWithTheAccountAndAfterAYear() throws Exception {
        User user = newUser(Role.CLIENTE);
        send(user, "{\"message\": \"Se borra con la cuenta\"}", "10.6.0.5");
        post("/api/users/" + user.getId() + "/deletion", user, "{\"currentPassword\": \"%s\"}".formatted(PASSWORD))
                .andExpect(status().isOk());
        assertThat(messages.findAll()).noneMatch(message -> user.getId().equals(message.getUserId()));

        SupportMessage old = messages.save(new SupportMessage(null, "Ana", "ana@prueba.test", "", "", "Un mensaje viejo"));
        SupportMessage recent = messages.save(new SupportMessage(null, "Ana", "ana@prueba.test", "", "", "Un mensaje nuevo"));
        jdbc.update("update support_messages set created_at = now() - interval '366 days' where id = ?", old.getId());
        supportService.deleteOld();
        assertThat(messages.existsById(old.getId())).isFalse();
        assertThat(messages.existsById(recent.getId())).isTrue();
    }

    @Test
    void theAdminRepliesFromTheWeb() throws Exception {
        User admin = newUser(Role.ADMIN);
        User user = newUser(Role.CLIENTE);
        SupportMessage message = messages.save(
                new SupportMessage(null, "Ana", "ana@prueba.test", "Una cita", "", "¿A qué hora era?"));
        String path = "/api/admin/messages/" + message.getId() + "/reply";

        post(path, user, "{\"text\": \"Hola\"}").andExpect(status().isForbidden());
        post(path, admin, "{\"text\": \"  \"}").andExpect(status().isBadRequest());

        // Si el correo no sale, sigue pendiente y sin respuesta
        doThrow(new MailSendException("sin conexión")).doNothing().when(emailService)
                .sendSupportReply(anyString(), anyString(), anyString(), anyString());
        post(path, admin, "{\"text\": \"A las diez\"}").andExpect(status().isServiceUnavailable());
        assertThat(messages.findById(message.getId()).orElseThrow().isResolved()).isFalse();

        post(path, admin, "{\"text\": \" A las diez \"}").andExpect(status().isOk());
        verify(emailService, times(2)).sendSupportReply("ana@prueba.test", "Una cita", "¿A qué hora era?", "A las diez");
        get("/api/admin/messages?resolved=true", admin)
                .andExpect(jsonPath("$[0].id").value(message.getId()))
                .andExpect(jsonPath("$[0].replies.length()").value(1))
                .andExpect(jsonPath("$[0].replies[0].text").value("A las diez"));

        messages.deleteById(message.getId());
        assertThat(jdbc.queryForObject("select count(*) from support_replies where message_id = ?", Long.class, message.getId())).isZero();
    }

    // El correo no está comprobado: nadie puede llenar el de otra persona de "Hemos recibido tu aviso"
    @Test
    void anEmailGetsFewReceiptsADayButEveryReportIsKept() throws Exception {
        String email = newEmail();
        long before = messages.count();
        for (int i = 0; i < 6; i++) {
            assertThat(send(null, "{\"email\": \"%s\", \"message\": \"Un aviso cualquiera\", \"report\": true}".formatted(email),
                    "10.60." + i + ".1")).isEqualTo(200);
        }
        verify(emailService, times(3)).sendReportReceived(email);
        assertThat(messages.count()).isEqualTo(before + 6);
    }
}
