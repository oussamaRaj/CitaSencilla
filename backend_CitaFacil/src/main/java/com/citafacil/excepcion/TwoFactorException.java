package com.citafacil.excepcion;

/**
 * La contraseña es correcta, pero falta el código de verificación del móvil o no es válido.
 */
public class TwoFactorException extends RuntimeException {

    public TwoFactorException(String message) {
        super(message);
    }
}
