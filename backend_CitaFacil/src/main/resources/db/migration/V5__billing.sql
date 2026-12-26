-- Pago de la suscripción con Stripe. Los datos de la tarjeta solo los tiene Stripe.
ALTER TABLE businesses
    ADD COLUMN stripe_customer_id VARCHAR(255) UNIQUE,
    ADD COLUMN billing_state VARCHAR(20) NOT NULL DEFAULT 'NONE'
        CONSTRAINT businesses_billing_state_check
        CHECK (billing_state IN ('NONE', 'RENEWING', 'CANCELLING', 'PAST_DUE')),
    ADD COLUMN renews_on DATE;
