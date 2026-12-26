package com.citafacil.billing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Llamadas a la API de Stripe. El precio, el IVA y el portal se crean solos la primera vez:
 * no hay que configurar nada en el panel de Stripe.
 */
@Component
public class StripeGateway {

    private static final Logger log = LoggerFactory.getLogger(StripeGateway.class);

    private static final String API_VERSION = "2026-12-16.endive";
    private static final String PRICE_CENTS = "1000";   // Precio de ejemplo
    private static final String VAT_PERCENT = "21";
    // Si cambia el precio o el IVA hay que cambiar también estas claves, para que se cree uno nuevo
    private static final String PRICE_KEY = "citasencilla_mensual_1000";
    private static final String VAT_KEY = "citasencilla_iva_21";
    private static final String PORTAL_KEY = "citasencilla_portal_1";

    private static final String SECRET_KEY_FORMAT = "(sk|rk)_(test|live)_[A-Za-z0-9]{20,}";

    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
    };

    private final RestClient client;
    private final boolean configured;

    public StripeGateway(
            @Value("${stripe.secret-key}") String secretKey,
            @Value("${stripe.api-url}") String apiUrl) {

        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requests.setReadTimeout(Duration.ofSeconds(20));

        this.configured = !secretKey.isBlank();
        if (configured && !secretKey.trim().matches(SECRET_KEY_FORMAT)) {
            // Nunca se escribe la clave: solo cómo de larga es
            log.warn("STRIPE_SECRET_KEY no parece una clave secreta completa (tiene {} caracteres). "
                    + "Debe empezar por sk_test_ y copiarse entera", secretKey.trim().length());
        }
        this.client = RestClient.builder()
                .requestFactory(requests)
                .baseUrl(apiUrl)
                .defaultHeader("Authorization", "Bearer " + secretKey.trim())
                .defaultHeader("Stripe-Version", API_VERSION)
                .build();
    }

    public String createCustomer(Long businessId, String name, String email) {
        return id(post("/v1/customers", form(
                "name", name,
                "email", email,
                "preferred_locales[0]", "es",
                "metadata[business_id]", businessId.toString())));
    }

    /**
     * Página de Stripe para poner la tarjeta. Con trialEnd, no cobra nada hasta ese momento;
     * tiene que faltar al menos 48 horas.
     */
    public String createCheckout(String customerId, Long businessId, Instant trialEnd, String successUrl, String cancelUrl) {
        // Un pago a medias en otra pestaña podría acabar en dos suscripciones
        for (Map<String, Object> open : list("/v1/checkout/sessions?status=open&limit=100&customer=" + customerId)) {
            post("/v1/checkout/sessions/" + id(open) + "/expire", form());
        }

        MultiValueMap<String, String> data = form(
                "mode", "subscription",
                "customer", customerId,
                "line_items[0][price]", priceId(),
                "line_items[0][quantity]", "1",
                "line_items[0][tax_rates][0]", vatId(),
                "subscription_data[metadata][business_id]", businessId.toString(),
                "allowed_payment_method_types[0]", "card",
                "locale", "es",
                // Para que la factura salga con los datos fiscales del negocio
                "billing_address_collection", "required",
                "tax_id_collection[enabled]", "true",
                "customer_update[name]", "auto",
                "customer_update[address]", "auto",
                "success_url", successUrl,
                "cancel_url", cancelUrl);
        if (trialEnd != null) {
            data.add("subscription_data[trial_end]", String.valueOf(trialEnd.getEpochSecond()));
        }
        return (String) post("/v1/checkout/sessions", data).get("url");
    }

    /** Página de Stripe para cambiar la tarjeta, ver las facturas y darse de baja. */
    public String createPortal(String customerId, String returnUrl) {
        return (String) post("/v1/billing_portal/sessions", form(
                "customer", customerId,
                "configuration", portalId(),
                "locale", "es",
                "return_url", returnUrl)).get("url");
    }

    /** La suscripción en marcha del cliente. Vacío si no tiene, o si ya ha terminado. */
    public Optional<StripeSubscription> findSubscription(String customerId) {
        return list("/v1/subscriptions?limit=100&customer=" + customerId).stream()
                .map(this::toSubscription)
                .flatMap(Optional::stream)
                .findFirst();
    }

    private Optional<StripeSubscription> toSubscription(Map<String, Object> subscription) {
        StripeSubscription.Status status = switch ((String) subscription.get("status")) {
            case "trialing" -> StripeSubscription.Status.TRIALING;
            case "active" -> StripeSubscription.Status.ACTIVE;
            case "past_due" -> StripeSubscription.Status.PAST_DUE;
            default -> null;
        };
        if (status == null) {
            return Optional.empty();
        }

        Map<String, Object> item = data(asMap(subscription.get("items"))).getFirst();
        Instant periodEnd = instant(item.get("current_period_end"));
        Instant cancelAt = instant(subscription.get("cancel_at"));
        boolean atPeriodEnd = Boolean.TRUE.equals(subscription.get("cancel_at_period_end"));

        return Optional.of(new StripeSubscription(
                status,
                instant(item.get("current_period_start")),
                periodEnd,
                cancelAt != null ? cancelAt : atPeriodEnd ? periodEnd : null));
    }

    private String priceId() {
        return list("/v1/prices?active=true&lookup_keys[]=" + PRICE_KEY).stream()
                .findFirst()
                .map(this::id)
                .orElseGet(() -> id(post("/v1/prices", form(
                        "currency", "eur",
                        "unit_amount", PRICE_CENTS,
                        "tax_behavior", "exclusive",
                        "recurring[interval]", "month",
                        "lookup_key", PRICE_KEY,
                        "product_data[name]", "CitaSencilla, suscripción mensual"))));
    }

    private String vatId() {
        return findByKey("/v1/tax_rates?active=true&limit=100", VAT_KEY)
                .orElseGet(() -> id(post("/v1/tax_rates", form(
                        "display_name", "IVA",
                        "percentage", VAT_PERCENT,
                        "inclusive", "false",
                        "country", "ES",
                        "metadata[key]", VAT_KEY))));
    }

    private String portalId() {
        return findByKey("/v1/billing_portal/configurations?active=true&limit=100", PORTAL_KEY)
                .orElseGet(() -> id(post("/v1/billing_portal/configurations", form(
                        "features[invoice_history][enabled]", "true",
                        "features[payment_method_update][enabled]", "true",
                        "features[customer_update][enabled]", "true",
                        "features[customer_update][allowed_updates][0]", "name",
                        "features[customer_update][allowed_updates][1]", "email",
                        "features[customer_update][allowed_updates][2]", "address",
                        "features[customer_update][allowed_updates][3]", "tax_id",
                        "features[subscription_cancel][enabled]", "true",
                        "features[subscription_cancel][mode]", "at_period_end",
                        "metadata[key]", PORTAL_KEY))));
    }

    private Optional<String> findByKey(String path, String key) {
        return list(path).stream()
                .filter(item -> key.equals(asMap(item.get("metadata")).get("key")))
                .findFirst()
                .map(this::id);
    }

    /* Peticiones */

    private List<Map<String, Object>> list(String path) {
        checkConfigured();
        try {
            return data(client.get().uri(path).retrieve().body(JSON));
        } catch (RestClientException e) {
            throw translate(e);
        }
    }

    private Map<String, Object> post(String path, MultiValueMap<String, String> form) {
        checkConfigured();
        try {
            return client.post().uri(path)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JSON);
        } catch (RestClientException e) {
            throw translate(e);
        }
    }

    private void checkConfigured() {
        if (!configured) {
            throw new PaymentUnavailableException("El pago con tarjeta todavía no está disponible");
        }
    }

    private PaymentUnavailableException translate(RestClientException e) {
        if (e instanceof RestClientResponseException response) {
            String body = response.getResponseBodyAsString();
            if (body.contains("\"resource_missing\"") && body.contains("No such customer")) {
                return new CustomerNotFoundException(e);
            }
            if (response.getStatusCode().value() == 401) {
                log.error("Stripe no reconoce la clave. Revisa STRIPE_SECRET_KEY");
            } else {
                log.error("Stripe ha respondido {}: {}", response.getStatusCode(), body);
            }
        }
        return new PaymentUnavailableException("No hemos podido conectar con el sistema de pago. Inténtalo dentro de unos minutos", e);
    }

    private static MultiValueMap<String, String> form(String... pairs) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            form.add(pairs[i], pairs[i + 1]);
        }
        return form;
    }

    private String id(Map<String, Object> object) {
        return (String) object.get("id");
    }

    private static Instant instant(Object seconds) {
        return seconds == null ? null : Instant.ofEpochSecond(((Number) seconds).longValue());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value == null ? Map.of() : (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> data(Map<String, Object> list) {
        return (List<Map<String, Object>>) list.get("data");
    }
}
