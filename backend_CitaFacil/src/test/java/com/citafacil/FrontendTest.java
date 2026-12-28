package com.citafacil;

import com.citafacil.entity.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La web se guarda en el navegador para ir más rápida. Los datos de las personas, nunca. */
class FrontendTest extends IntegrationTest {

    @Test
    void theBrowserKeepsTheFilesButAsksIfTheyChanged() throws Exception {
        for (String path : new String[]{"/index.html", "/pages/login.html", "/css/base.css", "/js/api.js"}) {
            get(path, null).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-cache"))
                    .andExpect(header().exists("Last-Modified"))
                    .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")));
        }
        get("/assets/fonts/funnel-sans.woff2", null).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }

    @Test
    void theDataIsNeverKept() throws Exception {
        get("/api/businesses", newUser(Role.CLIENTE)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    // Si alguien cambia ese estilo y no la huella, el navegador lo bloquearía sin avisar
    @Test
    void theOnlyInlineStyleIsTheAllowedOne() throws Exception {
        for (String path : new String[]{"/index.html", "/pages/login.html", "/pages/panel.html", "/pages/reserva.html"}) {
            MockHttpServletResponse response = get(path, null).andReturn().getResponse();
            String html = response.getContentAsString();
            String style = html.substring(html.indexOf("<style>") + 7, html.indexOf("</style>"));
            String hash = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(style.getBytes(StandardCharsets.UTF_8)));

            assertThat(html.split("<style").length).isEqualTo(2);
            assertThat(response.getHeader("Content-Security-Policy")).contains("'sha256-" + hash + "'");
        }
    }

    // El NIF y el domicilio son de una persona: una sola página, y fuera de los buscadores
    @Test
    void theOwnerDetailsAreOnlyInTheLegalNotice() throws Exception {
        String notice = get("/pages/aviso-legal.html", null).andReturn().getResponse().getContentAsString();
        assertThat(notice).contains("content=\"noindex", "data-titular=\"nif\"", "data-titular=\"domicilio\"");
        for (String path : new String[]{"/index.html", "/pages/privacidad.html", "/pages/condiciones.html", "/pages/contacto.html"}) {
            String html = get(path, null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(html).doesNotContain("data-titular=\"nif\"", "data-titular=\"domicilio\"");
        }
        assertThat(get("/pages/privacidad.html", null).andReturn().getResponse().getContentAsString())
                .contains("data-titular=\"nombre\"", "href=\"aviso-legal.html\"");
    }

    // Google los pide sin sesión. El aviso legal no va en el mapa: lleva datos personales
    @Test
    void searchEnginesFindTheMap() throws Exception {
        String robots = get("/robots.txt", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(robots).contains("Disallow: /api/", "Sitemap: https://citasencilla.es/sitemap.xml");
        String map = get("/sitemap.xml", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(map).contains("<loc>https://citasencilla.es/</loc>").doesNotContain("aviso-legal");
    }
}
