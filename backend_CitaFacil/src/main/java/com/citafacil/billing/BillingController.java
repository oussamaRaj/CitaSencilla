package com.citafacil.billing;

import com.citafacil.dto.businessDTO.SubscriptionResponseDTO;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Pago de la suscripción de un negocio. Solo para su dueño. */
@RestController
@RequestMapping("/api/businesses/{id}/subscription")
public class BillingController {

    /** Página de Stripe a la que hay que ir. */
    public record RedirectDTO(String url) {
    }

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @PostMapping("/checkout")
    public RedirectDTO checkout(@PathVariable Long id) {
        return new RedirectDTO(billingService.startCheckout(id));
    }

    @PostMapping("/portal")
    public RedirectDTO portal(@PathVariable Long id) {
        return new RedirectDTO(billingService.openPortal(id));
    }

    @PostMapping("/refresh")
    public SubscriptionResponseDTO refresh(@PathVariable Long id) {
        return SubscriptionResponseDTO.from(billingService.refresh(id));
    }
}
