package com.citafacil.billing;

/** El cliente guardado no existe en esta cuenta de Stripe. Pasa al cambiar la clave de pruebas por la real. */
public class CustomerNotFoundException extends PaymentUnavailableException {

    public CustomerNotFoundException(Throwable cause) {
        super("No encontramos tu suscripción. Escríbenos y lo revisamos", cause);
    }
}
