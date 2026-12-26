package com.citafacil.billing;

import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.security.BusinessAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Pago de la suscripción. Stripe manda: aquí solo se copia su estado, al volver de sus páginas y cada hora.
 * Las llamadas a Stripe van fuera de las transacciones, para no tener la base de datos esperando.
 */
@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    // Con menos días de prueba, Stripe no permite retrasar el primer cobro (pide 48 horas)
    private static final int MIN_FREE_DAYS = 3;
    // Margen para que la renovación se cobre y se copie sin cortar las reservas
    private static final int RENEWAL_MARGIN_DAYS = 2;
    // Días que se mantienen las reservas mientras Stripe reintenta un cobro fallido
    private static final int PAST_DUE_DAYS = 5;

    private final StripeGateway stripe;
    private final BusinessRepository businessRepository;
    private final BusinessAccess businessAccess;
    private final TransactionTemplate transaction;
    private final String panelUrl;
    private final boolean payments;

    public BillingService(
            StripeGateway stripe,
            BusinessRepository businessRepository,
            BusinessAccess businessAccess,
            TransactionTemplate transaction,
            @Value("${app.url}") String appUrl,
            @Value("${app.payments}") boolean payments) {
        this.stripe = stripe;
        this.businessRepository = businessRepository;
        this.businessAccess = businessAccess;
        this.transaction = transaction;
        this.payments = payments;
        this.panelUrl = appUrl + "/pages/panel.html";
    }

    /** Devuelve la dirección de la página de Stripe donde se pone la tarjeta. */
    public String startCheckout(Long businessId) {
        Business business = findOwn(businessId);

        if (!payments) {
            throw new IllegalArgumentException("CitaSencilla es gratis: no hay nada que pagar");
        }
        if (business.getStatus() != BusinessStatus.APPROVED) {
            throw new IllegalArgumentException("El negocio tiene que estar publicado para activar la suscripción");
        }

        // Puede haber pagado en otra pestaña y no saberse todavía
        if (business.getStripeCustomerId() != null) {
            business = copyFromStripe(business);
        }
        if (business.getBillingState() != BillingState.NONE) {
            throw new IllegalArgumentException("Ya tienes la suscripción activada");
        }

        if (business.getStripeCustomerId() == null) {
            String customerId = stripe.createCustomer(businessId, business.getName(), ownerEmail(businessId));
            business = update(businessId, b -> b.setStripeCustomerId(customerId));
        }

        return stripe.createCheckout(business.getStripeCustomerId(), businessId, firstCharge(business),
                returnUrl(businessId, "hecho"), returnUrl(businessId, "cancelado"));
    }

    /** Devuelve la dirección de la página de Stripe para la tarjeta, las facturas y la baja. */
    public String openPortal(Long businessId) {
        Business business = findOwn(businessId);

        if (business.getStripeCustomerId() == null) {
            throw new IllegalArgumentException("Todavía no has activado la suscripción");
        }
        return stripe.createPortal(business.getStripeCustomerId(), returnUrl(businessId, "gestion"));
    }

    /** Al volver de Stripe: copia lo que ha pasado allí. */
    public Business refresh(Long businessId) {
        Business business = findOwn(businessId);
        return business.getStripeCustomerId() == null ? business : copyFromStripe(business);
    }

    // Renovaciones, cobros fallidos y bajas
    @Scheduled(initialDelayString = "${stripe.sync.initial-delay:PT2M}", fixedDelayString = "PT1H")
    public void refreshAll() {
        for (Business business : businessRepository.findByStripeCustomerIdIsNotNull()) {
            try {
                copyFromStripe(business);
            } catch (RuntimeException e) {
                log.error("No se ha podido actualizar la suscripción del negocio {}", business.getId(), e);
            }
        }
    }

    private Business copyFromStripe(Business business) {
        Optional<StripeSubscription> subscription;
        try {
            subscription = stripe.findSubscription(business.getStripeCustomerId());
        } catch (CustomerNotFoundException e) {
            return update(business.getId(), b -> {
                b.setStripeCustomerId(null);
                apply(b, Optional.empty());
            });
        }
        return update(business.getId(), b -> apply(b, subscription));
    }

    static void apply(Business business, Optional<StripeSubscription> found) {
        LocalDate today = LocalDate.now();

        if (found.isEmpty()) {
            // Ha terminado. Quita el margen de renovación, que ya no se va a usar
            if (business.getBillingState() == BillingState.RENEWING
                    && business.getPaidUntil() != null && business.getPaidUntil().isAfter(today)) {
                business.setPaidUntil(today);
            }
            business.setBillingState(BillingState.NONE);
            business.setRenewsOn(null);
            return;
        }

        StripeSubscription subscription = found.get();
        boolean cancelling = subscription.endsAt() != null;

        switch (subscription.status()) {
            // Tarjeta puesta, sin cobrar todavía: sigue en su mes gratis
            case TRIALING -> business.setBillingState(cancelling ? BillingState.CANCELLING : BillingState.RENEWING);
            case ACTIVE -> {
                business.setBillingState(cancelling ? BillingState.CANCELLING : BillingState.RENEWING);
                business.setPaidUntil(cancelling
                        ? day(subscription.endsAt())
                        : day(subscription.periodEnd()).plusDays(RENEWAL_MARGIN_DAYS));
            }
            case PAST_DUE -> {
                business.setBillingState(BillingState.PAST_DUE);
                business.setPaidUntil(day(subscription.periodStart()).plusDays(PAST_DUE_DAYS));
            }
        }
        business.setRenewsOn(business.getBillingState() == BillingState.RENEWING ? day(subscription.periodEnd()) : null);
    }

    // Si queda mes gratis, el primer cobro es el último día. Null: se cobra al activarla
    private Instant firstCharge(Business business) {
        LocalDate trialEndsOn = business.getTrialEndsOn();
        if (trialEndsOn == null || ChronoUnit.DAYS.between(LocalDate.now(), trialEndsOn) < MIN_FREE_DAYS) {
            return null;
        }
        return trialEndsOn.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant();
    }

    private static LocalDate day(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneId.systemDefault());
    }

    private String returnUrl(Long businessId, String result) {
        return panelUrl + "?negocio=" + businessId + "&pago=" + result;
    }

    // Solo el dueño: el administrador no paga por otros
    private Business findOwn(Long businessId) {
        return businessRepository.findById(businessId)
                .filter(b -> businessRepository.existsByIdAndOwnerId(businessId, businessAccess.currentUserId()))
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    private String ownerEmail(Long businessId) {
        return transaction.execute(status -> businessRepository.findById(businessId).orElseThrow().getOwner().getEmail());
    }

    private Business update(Long businessId, Consumer<Business> change) {
        return transaction.execute(status -> {
            Business business = businessRepository.findById(businessId)
                    .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
            change.accept(business);
            return businessRepository.save(business);
        });
    }
}
