package com.citafacil.entity.business;

public enum SubscriptionStatus {
    FREE,       // Sin cobro: no tiene fecha de fin
    TRIAL,      // En su mes gratis
    ACTIVE,     // Pagada
    EXPIRED     // Sin pagar: no recibe reservas nuevas, conserva sus datos
}
