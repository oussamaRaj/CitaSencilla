package com.citafacil.excepcion;

public class TooManyLoginAttemptsException extends RuntimeException {
    public TooManyLoginAttemptsException() {
        super("Demasiados intentos. Prueba de nuevo en 15 minutos");
    }
}
