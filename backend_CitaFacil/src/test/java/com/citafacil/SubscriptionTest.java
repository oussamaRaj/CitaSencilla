package com.citafacil;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.SubscriptionStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mes gratis, suscripción pagada y qué pasa cuando caduca. */
class SubscriptionTest extends IntegrationTest {

    private Shop shop;
    private User client;

    @BeforeEach
    void setUp() {
        shop = newShop();
        client = newUser(Role.CLIENTE);
    }

    private void setDates(LocalDate trialEndsOn, LocalDate paidUntil) {
        Business business = businesses.findById(shop.id()).orElseThrow();
        business.setTrialEndsOn(trialEndsOn);
        business.setPaidUntil(paidUntil);
        businesses.save(business);
    }

    private String subscriptionPath() {
        return "/api/businesses/" + shop.id() + "/subscription";
    }

    @Test
    void freeMonthStartsWithTheFirstApprovalAndIsNotRepeated() throws Exception {
        User admin = newUser(Role.ADMIN);
        // Las fechas que mande el cliente se ignoran
        long id = idOf(post("/api/businesses", client, """
                {"name": "Nuevo", "type": "OTHER", "trialEndsOn": "2099-01-01", "paidUntil": "2099-01-01"}
                """).andExpect(status().isOk()));
        String path = "/api/admin/businesses/" + id;

        assertThat(businesses.findById(id).orElseThrow().subscriptionEndsOn()).isNull();

        patch(path + "/approve", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.status").value("TRIAL"))
                .andExpect(jsonPath("$.subscription.endsOn").value(LocalDate.now().plusMonths(1).toString()));

        Business business = businesses.findById(id).orElseThrow();
        business.setTrialEndsOn(LocalDate.now().minusDays(1));
        businesses.save(business);

        patch(path + "/suspend", admin, "{\"reason\": \"No hemos podido comprobar la dirección\"}").andExpect(status().isOk());
        patch(path + "/approve", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.status").value("EXPIRED"));
    }

    @Test
    void lastDayOfTheTrialStillCounts() throws Exception {
        setDates(LocalDate.now(), null);

        get(subscriptionPath(), shop.owner()).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TRIAL"))
                .andExpect(jsonPath("$.daysLeft").value(0));
        book(client, shop, nextMonday(), "10:00").andExpect(status().isOk());
    }

    @Test
    void expiredBusinessGetsNoNewBookingsButKeepsTheOldOnes() throws Exception {
        long id = idOf(book(client, shop, nextMonday(), "10:00").andExpect(status().isOk()));
        setDates(LocalDate.now().minusDays(1), null);

        get(subscriptionPath(), shop.owner()).andExpect(jsonPath("$.status").value("EXPIRED"));
        book(client, shop, nextMonday(), "12:00").andExpect(status().isBadRequest());
        get("/api/businesses", client).andExpect(jsonPath("$[*].id", not(hasItem(shop.id().intValue()))));
        get("/api/businesses/" + shop.id(), client).andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptsBookings").value(false));

        // La cita que ya tenía se puede ver, mover y confirmar
        get("/api/appointments/business/" + shop.id(), shop.owner()).andExpect(jsonPath("$.length()").value(1));
        patch("/api/appointments/" + id, client, "{\"startTime\": \"17:00\"}").andExpect(status().isOk());
        patch("/api/appointments/" + id + "/confirm", shop.owner(), null).andExpect(status().isOk());
    }

    @Test
    void payingOpensBookingsAgain() throws Exception {
        setDates(LocalDate.now().minusMonths(2), LocalDate.now().plusDays(20));

        get(subscriptionPath(), shop.owner())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.daysLeft").value(20));
        get("/api/businesses", client).andExpect(jsonPath("$[*].id", hasItem(shop.id().intValue())));
        book(client, shop, nextMonday(), "10:00").andExpect(status().isOk());
    }

    @Test
    void payingDuringTheTrialKeepsTheFreeDays() {
        Business business = new Business();
        LocalDate today = LocalDate.now();
        business.setTrialEndsOn(today.plusDays(25));
        business.setPaidUntil(today.plusDays(5));

        assertThat(business.subscriptionEndsOn()).isEqualTo(today.plusDays(25));
        assertThat(business.subscriptionStatus(today)).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(business.subscriptionStatus(today.plusDays(10))).isEqualTo(SubscriptionStatus.TRIAL);
        assertThat(business.subscriptionStatus(today.plusDays(26))).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    void subscriptionIsPrivate() throws Exception {
        get(subscriptionPath(), client).andExpect(status().isBadRequest());
        get(subscriptionPath(), newShop().owner()).andExpect(status().isBadRequest());
        get(subscriptionPath(), null).andExpect(status().isUnauthorized());
        get(subscriptionPath(), newUser(Role.ADMIN)).andExpect(status().isOk());
        get("/api/businesses/" + shop.id(), client).andExpect(jsonPath("$.subscription").doesNotExist());
    }
}
