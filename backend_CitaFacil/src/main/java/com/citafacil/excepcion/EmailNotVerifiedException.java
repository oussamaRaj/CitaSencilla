package com.citafacil.excepcion;

/**
 * La contraseña es correcta, pero falta confirmar el correo con el código enviado.
 */
public class EmailNotVerifiedException extends RuntimeException {

    public EmailNotVerifiedException(String message) {
        super(message);
    }
}
