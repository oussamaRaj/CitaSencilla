package com.citafacil.entity.business;

/** Cómo está el cobro automático de la suscripción. */
public enum BillingState {
    NONE,        // Sin suscripción en Stripe
    RENEWING,    // Se cobra sola cada mes
    CANCELLING,  // Dada de baja: dura hasta el final de lo pagado
    PAST_DUE     // El último cobro ha fallado y Stripe lo está reintentando
}
