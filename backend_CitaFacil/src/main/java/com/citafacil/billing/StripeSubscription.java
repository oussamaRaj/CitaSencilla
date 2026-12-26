package com.citafacil.billing;

import java.time.Instant;

/** Lo que interesa de una suscripción de Stripe en marcha. endsAt solo tiene valor si está dada de baja. */
public record StripeSubscription(Status status, Instant periodStart, Instant periodEnd, Instant endsAt) {

    public enum Status { TRIALING, ACTIVE, PAST_DUE }
}
