package com.citafacil.billing;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Peticiones a Stripe contra un servidor local de mentira. */
class StripeGatewayTest {

    private final Map<String, String> answers = new TreeMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private int errorStatus;
    private String version;
    private String authorization;
    private HttpServer server;
    private StripeGateway gateway;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getQuery();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String key = exchange.getRequestMethod() + " " + path;
            requests.add(key + " " + (query == null ? URLDecoder.decode(body, StandardCharsets.UTF_8) : query));
            version = exchange.getRequestHeaders().getFirst("Stripe-Version");
            authorization = exchange.getRequestHeaders().getFirst("Authorization");

            byte[] answer = answers.getOrDefault(key, "{\"data\": []}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(errorStatus == 0 ? 200 : errorStatus, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        gateway = new StripeGateway("sk_test_mentira", "http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String request(String start) {
        return requests.stream().filter(r -> r.startsWith(start)).findFirst().orElseThrow();
    }

    @Test
    void checkoutCreatesPriceAndVatTheFirstTime() {
        answers.put("POST /v1/prices", "{\"id\": \"price_1\"}");
        answers.put("POST /v1/tax_rates", "{\"id\": \"txr_1\"}");
        answers.put("POST /v1/checkout/sessions", "{\"id\": \"cs_2\", \"url\": \"https://pago.test\"}");
        answers.put("GET /v1/checkout/sessions", "{\"data\": [{\"id\": \"cs_1\"}]}");

        String url = gateway.createCheckout("cus_1", 7L, Instant.ofEpochSecond(1800000000), "https://ok", "https://no");

        assertThat(url).isEqualTo("https://pago.test");
        assertThat(version).isEqualTo("2026-12-16.endive");
        assertThat(authorization).isEqualTo("Bearer sk_test_mentira");
        assertThat(request("POST /v1/prices")).contains("unit_amount=1000", "currency=eur", "recurring[interval]=month",
                "tax_behavior=exclusive");
        assertThat(request("POST /v1/tax_rates")).contains("percentage=21", "inclusive=false");
        assertThat(request("POST /v1/checkout/sessions/cs_1/expire")).isNotNull();
        assertThat(request("POST /v1/checkout/sessions mode")).contains("customer=cus_1", "line_items[0][price]=price_1",
                "line_items[0][tax_rates][0]=txr_1", "allowed_payment_method_types[0]=card", "subscription_data[trial_end]=1800000000",
                "success_url=https://ok", "cancel_url=https://no");
    }

    @Test
    void checkoutReusesPriceAndVat() {
        answers.put("GET /v1/prices", "{\"data\": [{\"id\": \"price_9\"}]}");
        answers.put("GET /v1/tax_rates", """
                {"data": [{"id": "txr_otro", "metadata": {}}, {"id": "txr_9", "metadata": {"key": "citasencilla_iva_21"}}]}
                """);
        answers.put("POST /v1/checkout/sessions", "{\"url\": \"https://pago.test\"}");

        gateway.createCheckout("cus_1", 7L, null, "https://ok", "https://no");

        assertThat(requests).noneMatch(r -> r.startsWith("POST /v1/prices") || r.startsWith("POST /v1/tax_rates"));
        assertThat(request("POST /v1/checkout/sessions")).contains("price_9", "txr_9").doesNotContain("trial_end");
    }

    @Test
    void readsTheSubscriptionInProgress() {
        String item = "\"items\": {\"data\": [{\"current_period_start\": 1000, \"current_period_end\": 2000}]}";
        answers.put("GET /v1/subscriptions", """
                {"data": [{"status": "incomplete", %s},
                          {"status": "active", "cancel_at_period_end": false, "cancel_at": null, %s}]}
                """.formatted(item, item));

        assertThat(gateway.findSubscription("cus_1")).contains(new StripeSubscription(
                StripeSubscription.Status.ACTIVE, Instant.ofEpochSecond(1000), Instant.ofEpochSecond(2000), null));

        answers.put("GET /v1/subscriptions", """
                {"data": [{"status": "active", "cancel_at_period_end": true, "cancel_at": null, %s}]}
                """.formatted(item));
        assertThat(gateway.findSubscription("cus_1").orElseThrow().endsAt()).isEqualTo(Instant.ofEpochSecond(2000));

        answers.put("GET /v1/subscriptions", "{\"data\": []}");
        assertThat(gateway.findSubscription("cus_1")).isEmpty();
    }

    @Test
    void explainsErrorsWithoutDetails() {
        errorStatus = 400;
        answers.put("GET /v1/subscriptions", """
                {"error": {"code": "resource_missing", "message": "No such customer: 'cus_1'"}}""");
        assertThatThrownBy(() -> gateway.findSubscription("cus_1")).isInstanceOf(CustomerNotFoundException.class);

        answers.put("GET /v1/subscriptions", "{\"error\": {\"message\": \"detalle interno\"}}");
        assertThatThrownBy(() -> gateway.findSubscription("cus_1"))
                .isInstanceOf(PaymentUnavailableException.class).hasMessageNotContaining("detalle");

        assertThatThrownBy(() -> new StripeGateway("", "http://localhost:1").findSubscription("cus_1"))
                .hasMessage("El pago con tarjeta todavía no está disponible");
    }
}
