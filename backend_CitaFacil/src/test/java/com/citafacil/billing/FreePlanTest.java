package com.citafacil.billing;

import com.citafacil.IntegrationTest;
import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Con el cobro apagado nadie paga y nada caduca. Al encenderlo, cada negocio tiene su mes gratis. */
@TestPropertySource(properties = "app.payments=false")
class FreePlanTest extends IntegrationTest {

    private Business reload(Shop shop) {
        return businesses.findById(shop.id()).orElseThrow();
    }

    private Shop expired(BillingState billing) {
        Shop shop = newShop();
        shop.business().setTrialEndsOn(LocalDate.now().minusDays(40));
        shop.business().setPaidUntil(LocalDate.now().minusDays(3));
        shop.business().setBillingState(billing);
        shop.business().setStripeCustomerId(billing == BillingState.NONE ? null : "cus_" + shop.id());
        businesses.save(shop.business());
        return shop;
    }

    private void start(boolean payments, String stripeKey) {
        new PlanStarter(businesses, payments, stripeKey).run(null);
    }

    @Test
    void aNewBusinessIsFreeWithoutAnEndDateAndCannotPay() throws Exception {
        Shop shop = newShop(BusinessStatus.PENDING);
        shop.business().setTrialEndsOn(null);
        businesses.save(shop.business());
        User admin = newUser(Role.ADMIN);

        patch("/api/admin/businesses/" + shop.id() + "/approve", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.status").value("FREE"))
                .andExpect(jsonPath("$.subscription.endsOn").doesNotExist());
        book(newUser(Role.CLIENTE), shop, nextMonday(), "10:00").andExpect(status().isOk());

        post("/api/businesses/" + shop.id() + "/subscription/checkout", shop.owner(), null).andExpect(status().isBadRequest());
        patch("/api/admin/businesses/" + shop.id() + "/free-until", admin, "{\"date\": \"" + LocalDate.now().plusDays(3) + "\"}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(stripe);
    }

    @Test
    void startingWithoutPaymentsReopensTheExpiredOnes() {
        Shop unpaid = expired(BillingState.NONE);
        Shop testing = expired(BillingState.RENEWING);

        start(false, "sk_test_1");

        for (Shop shop : new Shop[]{unpaid, testing}) {
            assertThat(reload(shop).acceptsBookings(LocalDate.now())).isTrue();
            assertThat(reload(shop).getBillingState()).isEqualTo(BillingState.NONE);
            assertThat(reload(shop).getStripeCustomerId()).isNull();
        }
    }

    @Test
    void whoReallyPaysKeepsSeeingTheSubscription() {
        Shop paying = expired(BillingState.RENEWING);

        start(false, "sk_live_1");

        assertThat(reload(paying).getBillingState()).isEqualTo(BillingState.RENEWING);
        assertThat(reload(paying).getStripeCustomerId()).isNotNull();
    }

    @Test
    void turningPaymentsOnGivesAFreeMonthOnlyOnce() {
        Shop free = newShop();
        Shop pending = newShop(BusinessStatus.PENDING);
        Shop old = expired(BillingState.NONE);
        for (Shop shop : new Shop[]{free, pending}) {
            shop.business().setTrialEndsOn(null);
            businesses.save(shop.business());
        }

        start(true, "");
        start(true, "");

        assertThat(reload(free).getTrialEndsOn()).isEqualTo(LocalDate.now().plusMonths(1));
        assertThat(reload(pending).getTrialEndsOn()).isNull();
        assertThat(reload(old).acceptsBookings(LocalDate.now())).isFalse();
    }
}
