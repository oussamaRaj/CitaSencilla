package com.citafacil;

import com.citafacil.entity.business.Business;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El dueño cambia los datos de su negocio, uno a uno. */
class BusinessDetailsTest extends IntegrationTest {

    private Shop shop;
    private String path;

    @BeforeEach
    void setUp() {
        shop = newShop();
        path = "/api/businesses/" + shop.id();
    }

    @Test
    void theOwnerChangesOneDetailAndTheRestStays() throws Exception {
        patch(path, shop.owner(), "{\"name\": \"  Peluquería   Nuria \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Peluquería Nuria"));
        patch(path, shop.owner(), "{\"phone\": \" 912 345 678 \"}").andExpect(status().isOk());
        patch(path, shop.owner(), "{\"address\": \"Calle Mayor 3,\\nMadrid\", \"type\": \"BEAUTY\"}").andExpect(status().isOk());
        patch(path, shop.owner(), "{\"description\": \"Cortes.\\nY color.\"}").andExpect(status().isOk());

        Business saved = businesses.findById(shop.id()).orElseThrow();
        assertThat(saved.getName()).isEqualTo("Peluquería Nuria");
        assertThat(saved.getPhone()).isEqualTo("912 345 678");
        assertThat(saved.getAddress()).isEqualTo("Calle Mayor 3, Madrid");
        assertThat(saved.getDescription()).isEqualTo("Cortes.\nY color.");
        assertThat(saved.getType().name()).isEqualTo("BEAUTY");
    }

    @Test
    void wrongDetailsAreRejected() throws Exception {
        String before = businesses.findById(shop.id()).orElseThrow().getName();

        patch(path, shop.owner(), "{\"name\": \"   \"}").andExpect(status().isBadRequest());
        patch(path, shop.owner(), "{\"name\": \"" + "a".repeat(256) + "\"}").andExpect(status().isBadRequest());
        patch(path, shop.owner(), "{\"phone\": \"12345\"}").andExpect(status().isBadRequest());
        patch(path, shop.owner(), "{\"phone\": \"llámame\"}").andExpect(status().isBadRequest());
        patch(path, shop.owner(), "{\"description\": \"" + "a".repeat(256) + "\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La descripción no puede tener más de 255 caracteres"));

        assertThat(businesses.findById(shop.id()).orElseThrow().getName()).isEqualTo(before);
    }
}
