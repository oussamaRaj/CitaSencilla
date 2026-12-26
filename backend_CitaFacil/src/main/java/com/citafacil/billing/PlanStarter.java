package com.citafacil.billing;

import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.service.BusinessService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Al arrancar, pone los negocios de acuerdo con app.payments.
 * Sin cobro, son gratis y no caducan. Al empezar a cobrar, a cada uno le empieza su mes gratis.
 */
@Component
public class PlanStarter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlanStarter.class);

    private final BusinessRepository businesses;
    private final boolean payments;
    private final boolean realMoney;

    public PlanStarter(
            BusinessRepository businesses,
            @Value("${app.payments}") boolean payments,
            @Value("${stripe.secret-key}") String stripeKey) {
        this.businesses = businesses;
        this.payments = payments;
        this.realMoney = stripeKey.trim().startsWith("sk_live_");
    }

    @Override
    public void run(ApplicationArguments arguments) {
        List<Business> all = businesses.findAll();
        all.forEach(payments ? this::startFreeMonth : this::makeFree);
        businesses.saveAll(all);
        log.info(payments ? "Cobro encendido: un mes gratis y después suscripción" : "Modo gratis: nadie paga y ningún negocio caduca");
    }

    private void startFreeMonth(Business business) {
        boolean approved = business.getStatus() == BusinessStatus.APPROVED || business.getStatus() == BusinessStatus.SUSPENDED;
        if (approved && business.subscriptionEndsOn() == null) {
            business.setTrialEndsOn(LocalDate.now().plusMonths(BusinessService.TRIAL_MONTHS));
        }
    }

    private void makeFree(Business business) {
        if (business.getBillingState() != BillingState.NONE) {
            if (realMoney) {
                // Se le sigue cobrando en Stripe: tiene que poder verlo y darse de baja
                log.warn("El negocio {} todavía tiene una suscripción de pago en Stripe", business.getId());
                return;
            }
            business.setBillingState(BillingState.NONE);
            business.setRenewsOn(null);
            business.setStripeCustomerId(null);
        }
        business.setTrialEndsOn(null);
        business.setPaidUntil(null);
    }
}
