package com.citafacil.dto.businessDTO;

import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.SubscriptionStatus;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Suscripción de un negocio. Solo la ven su dueño y el administrador.
 * endsOn es el último día en que puede recibir reservas; status es null si nunca se ha aprobado.
 * Con status FREE no hay fecha: es gratis y no caduca.
 * renewsOn es el día del próximo cobro, si hay alguno previsto.
 */
public record SubscriptionResponseDTO(
        SubscriptionStatus status,
        LocalDate endsOn,
        long daysLeft,
        BillingState billing,
        LocalDate renewsOn
) {

    public static SubscriptionResponseDTO from(Business business) {
        LocalDate today = LocalDate.now();
        LocalDate endsOn = business.subscriptionEndsOn();
        long daysLeft = endsOn == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(today, endsOn));

        return new SubscriptionResponseDTO(business.subscriptionStatus(today), endsOn, daysLeft,
                business.getBillingState(), business.getRenewsOn());
    }
}
