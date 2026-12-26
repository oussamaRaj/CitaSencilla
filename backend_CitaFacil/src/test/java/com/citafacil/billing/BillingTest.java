package com.citafacil.billing;

import com.citafacil.IntegrationTest;
import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pagar la suscripción, renovarla y darse de baja. */
class BillingTest extends IntegrationTest {

    @Autowired private BillingService billingService;

    private final LocalDate today = LocalDate.now();
    private Shop shop;
    private String path;
    private String customer;

    @BeforeEach
    void setUp() {
        shop = newShop();
        path = "/api/businesses/" + shop.id() + "/subscription";
        customer = "cus_" + shop.id();
        when(stripe.createCustomer(any(), any(), any())).thenAnswer(call -> "cus_" + call.getArgument(0));
        when(stripe.createCheckout(any(), any(), any(), any(), any())).thenReturn("https://pago.test");
        when(stripe.createPortal(any(), any())).thenReturn("https://portal.test");
        when(stripe.findSubscription(any())).thenReturn(Optional.empty());
    }

    private Business business() {
        return businesses.findById(shop.id()).orElseThrow();
    }

    private void trialUntil(LocalDate day) {
        Business business = business();
        business.setTrialEndsOn(day);
        businesses.save(business);
    }

    private static Instant at(LocalDate day) {
        return day.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant();
    }

    private void stripeHas(StripeSubscription.Status status, LocalDate start, LocalDate end, LocalDate endsAt) {
        when(stripe.findSubscription(customer)).thenReturn(Optional.of(new StripeSubscription(
                status, at(start), at(end), endsAt == null ? null : at(endsAt))));
    }

    private void checkout() throws Exception {
        post(path + "/checkout", shop.owner(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://pago.test"));
    }

    @Test
    void payingDuringTheTrialDelaysTheFirstCharge() throws Exception {
        trialUntil(today.plusDays(20));
        checkout();

        ArgumentCaptor<Instant> firstCharge = ArgumentCaptor.forClass(Instant.class);
        verify(stripe).createCheckout(eq(customer), eq(shop.id()), firstCharge.capture(), any(), any());
        assertThat(LocalDate.ofInstant(firstCharge.getValue(), ZoneId.systemDefault())).isEqualTo(today.plusDays(20));

        stripeHas(StripeSubscription.Status.TRIALING, today, today.plusDays(20), null);
        post(path + "/refresh", shop.owner(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TRIAL"))
                .andExpect(jsonPath("$.billing").value("RENEWING"))
                .andExpect(jsonPath("$.renewsOn").value(today.plusDays(20).toString()));
    }

    @Test
    void payingAtTheEndOfTheTrialChargesNow() throws Exception {
        trialUntil(today.plusDays(2));
        checkout();
        verify(stripe).createCheckout(eq(customer), eq(shop.id()), isNull(), any(), any());
    }

    @Test
    void payingReopensAnExpiredBusinessAndCannotBeDoneTwice() throws Exception {
        trialUntil(today.minusDays(3));
        checkout();
        stripeHas(StripeSubscription.Status.ACTIVE, today, today.plusMonths(1), null);

        post(path + "/refresh", shop.owner(), null)
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.renewsOn").value(today.plusMonths(1).toString()));
        book(newUser(Role.CLIENTE), shop, nextMonday(), "10:00").andExpect(status().isOk());

        post(path + "/checkout", shop.owner(), null).andExpect(status().isBadRequest());
        verify(stripe).createCustomer(any(), any(), any());
    }

    @Test
    void renewalFailureAndCancellationAreCopiedEveryHour() throws Exception {
        trialUntil(today.minusMonths(2));
        checkout();

        stripeHas(StripeSubscription.Status.ACTIVE, today.minusMonths(1), today, null);
        billingService.refreshAll();
        assertThat(business().acceptsBookings(today.plusDays(1))).isTrue();

        // Cobro fallido: unos días de margen y se cierra
        stripeHas(StripeSubscription.Status.PAST_DUE, today, today.plusMonths(1), null);
        billingService.refreshAll();
        assertThat(business().getBillingState()).isEqualTo(BillingState.PAST_DUE);
        assertThat(business().getPaidUntil()).isEqualTo(today.plusDays(5));
        assertThat(business().getRenewsOn()).isNull();

        // Dado de baja: hasta el último día pagado, sin margen
        stripeHas(StripeSubscription.Status.ACTIVE, today, today.plusDays(12), today.plusDays(12));
        billingService.refreshAll();
        assertThat(business().getBillingState()).isEqualTo(BillingState.CANCELLING);
        assertThat(business().getPaidUntil()).isEqualTo(today.plusDays(12));

        when(stripe.findSubscription(customer)).thenReturn(Optional.empty());
        billingService.refreshAll();
        assertThat(business().getBillingState()).isEqualTo(BillingState.NONE);
        assertThat(business().getPaidUntil()).isEqualTo(today.plusDays(12));
    }

    @Test
    void oneBusinessFailingDoesNotStopTheOthers() throws Exception {
        checkout();
        Shop other = newShop();
        post("/api/businesses/" + other.id() + "/subscription/checkout", other.owner(), null).andExpect(status().isOk());
        when(stripe.findSubscription(customer)).thenThrow(new PaymentUnavailableException("sin conexión"));
        when(stripe.findSubscription("cus_" + other.id())).thenReturn(Optional.of(new StripeSubscription(
                StripeSubscription.Status.ACTIVE, at(today), at(today.plusMonths(1)), null)));

        billingService.refreshAll();
        assertThat(businesses.findById(other.id()).orElseThrow().getBillingState()).isEqualTo(BillingState.RENEWING);
    }

    @Test
    void customerOfAnotherStripeAccountIsCreatedAgain() throws Exception {
        checkout();
        when(stripe.findSubscription(customer)).thenThrow(new CustomerNotFoundException(null));
        when(stripe.createCustomer(any(), any(), any())).thenReturn(customer + "_nuevo");

        checkout();
        assertThat(business().getStripeCustomerId()).isEqualTo(customer + "_nuevo");
    }

    @Test
    void onlyTheOwnerOfAPublishedBusinessCanPay() throws Exception {
        for (String action : new String[]{"/checkout", "/portal", "/refresh"}) {
            post(path + action, newUser(Role.CLIENTE), null).andExpect(status().isForbidden());
            post(path + action, newShop().owner(), null).andExpect(status().isBadRequest());
            post(path + action, newUser(Role.ADMIN), null).andExpect(status().isBadRequest());
            post(path + action, null, null).andExpect(status().isUnauthorized());
        }
        Shop pending = newShop(BusinessStatus.PENDING);
        post("/api/businesses/" + pending.id() + "/subscription/checkout", pending.owner(), null)
                .andExpect(status().isBadRequest());
        verify(stripe, never()).createCustomer(any(), any(), any());
    }

    @Test
    void portalNeedsASubscriptionAndBlocksDeleting() throws Exception {
        post(path + "/portal", shop.owner(), null).andExpect(status().isBadRequest());
        checkout();
        post(path + "/portal", shop.owner(), null).andExpect(jsonPath("$.url").value("https://portal.test"));

        stripeHas(StripeSubscription.Status.ACTIVE, today, today.plusMonths(1), null);
        post(path + "/refresh", shop.owner(), null);
        delete("/api/businesses/" + shop.id(), shop.owner()).andExpect(status().isBadRequest());
        assertThat(businesses.existsById(shop.id())).isTrue();
    }

    @Test
    void paymentProblemsAreExplained() throws Exception {
        when(stripe.createCustomer(any(), any(), any())).thenThrow(new PaymentUnavailableException("No disponible"));
        post(path + "/checkout", shop.owner(), null).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("No disponible"));
    }
}
