package com.citafacil;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.notice.DecisionNotice;
import com.citafacil.notice.DecisionNotice.Kind;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lo que prometen las condiciones: motivos por escrito, orden alfabético y seguir viendo los datos. */
class DecisionTest extends IntegrationTest {

    private static final String REASON = "El teléfono publicado es de otro negocio";
    private static final String BODY = "{\"reason\": \"  " + REASON + "  \"}";

    private User admin;

    @BeforeEach
    void setUp() {
        admin = newUser(Role.ADMIN);
    }

    private void verifySent(Kind kind, User to, String business, String reason) {
        verify(emailService, timeout(3000)).sendDecision(new DecisionNotice(kind, to.getEmail(), business, reason));
    }

    @Test
    void theOwnerIsToldWhyAndKeepsTheirData() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);
        String path = "/api/admin/businesses/" + shop.id();

        patch(path + "/suspend", admin, BODY).andExpect(status().isOk())
                .andExpect(jsonPath("$.statusReason").value(REASON));
        verifySent(Kind.SUSPENDED, shop.owner(), "Negocio de prueba", REASON);

        get("/api/businesses/mine", shop.owner()).andExpect(jsonPath("$[0].status").value("SUSPENDED"))
                .andExpect(jsonPath("$[0].statusReason").value(REASON));
        get("/api/admin/actions", admin).andExpect(jsonPath("$[0].detail").value(org.hamcrest.Matchers.containsString(REASON)));
        // Su agenda sigue ahí, pero nadie más ve el negocio
        get("/api/appointments/business/" + shop.id(), shop.owner()).andExpect(status().isOk());
        get("/api/businesses/" + shop.id(), client).andExpect(status().isBadRequest());

        patch(path + "/approve", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.statusReason").doesNotExist());
        verifySent(Kind.REPUBLISHED, shop.owner(), "Negocio de prueba", null);
        get("/api/businesses/" + shop.id(), client).andExpect(jsonPath("$.statusReason").doesNotExist());
    }

    @Test
    void aRequestIsPublishedOrRejectedWithANotice() throws Exception {
        Shop pending = newShop(BusinessStatus.PENDING);
        Business business = pending.business();
        business.setTrialEndsOn(null);
        businesses.save(business);
        String path = "/api/admin/businesses/" + pending.id();

        patch(path + "/reject", admin, BODY).andExpect(status().isOk());
        verifySent(Kind.REJECTED, pending.owner(), "Negocio de prueba", REASON);
        patch(path + "/approve", admin, null).andExpect(status().isOk());
        verifySent(Kind.PUBLISHED, pending.owner(), "Negocio de prueba", null);
    }

    @Test
    void nothingChangesWithoutAReason() throws Exception {
        Shop shop = newShop();
        User client = newUser(Role.CLIENTE);

        for (String bad : new String[]{"{}", "{\"reason\": \"  porque  \"}", "{\"reason\": \"%s\"}".formatted("a".repeat(501))}) {
            patch("/api/admin/businesses/" + shop.id() + "/suspend", admin, bad).andExpect(status().isBadRequest());
        }
        patch("/api/admin/users/" + client.getId() + "/blocked", admin, "{\"blocked\": true}").andExpect(status().isBadRequest());

        assertThat(businesses.findById(shop.id()).orElseThrow().getStatus()).isEqualTo(BusinessStatus.APPROVED);
        assertThat(users.findById(client.getId()).orElseThrow().isBlocked()).isFalse();
        verify(emailService, after(200).never()).sendDecision(any());
    }

    @Test
    void aBlockedPersonIsToldWhy() throws Exception {
        User client = newUser(Role.CLIENTE);
        String path = "/api/admin/users/" + client.getId() + "/blocked";

        patch(path, admin, "{\"blocked\": true, \"reason\": \"" + REASON + "\"}").andExpect(status().isOk());
        verifySent(Kind.BLOCKED, client, null, REASON);
        patch(path, admin, "{\"blocked\": false}").andExpect(status().isOk());
        verifySent(Kind.UNBLOCKED, client, null, null);
    }

    @Test
    void theOwnerCannotWriteTheReason() throws Exception {
        post("/api/businesses", newUser(Role.CLIENTE), "{\"name\": \"Nuevo\", \"type\": \"OTHER\", \"statusReason\": \"Todo bien\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.statusReason").doesNotExist());
    }

    @Test
    void theListIsAlphabeticalWithoutCaringAboutAccents() throws Exception {
        for (String name : new String[]{"Zeta orden", "Óptica orden", "peluquería orden", "Academia orden"}) {
            Business business = newShop().business();
            business.setName(name);
            business.setTrialEndsOn(LocalDate.now().plusDays(5));
            businesses.save(business);
        }

        String json = get("/api/businesses", newUser(Role.CLIENTE)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        List<String> names = JsonPath.read(json, "$[*].name");
        assertThat(names).filteredOn(name -> name.endsWith("orden"))
                .containsExactly("Academia orden", "Óptica orden", "peluquería orden", "Zeta orden");
    }

    @Test
    void whoReportsAContentGetsAReceipt() throws Exception {
        String json = "{\"email\": \"vecina@prueba.test\", \"topic\": \"Otro\", \"message\": \"Ese negocio usa mis fotos\", \"page\": \"reserva.html?negocio=7\", \"report\": %s}";

        post("/api/support", null, json.formatted("false")).andExpect(status().isOk());
        verify(emailService, never()).sendReportReceived(any());

        post("/api/support", null, json.formatted("true")).andExpect(status().isOk());
        verify(emailService).sendReportReceived("vecina@prueba.test");
        get("/api/admin/messages", admin).andExpect(jsonPath("$[0].topic").value("Aviso de contenido ilegal o falso"))
                .andExpect(jsonPath("$[0].page").value("reserva.html?negocio=7"));
    }
}
