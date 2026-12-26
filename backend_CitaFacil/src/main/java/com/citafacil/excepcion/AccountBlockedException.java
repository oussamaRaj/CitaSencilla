package com.citafacil.excepcion;

/** La contraseña es correcta, pero el administrador ha bloqueado la cuenta. */
public class AccountBlockedException extends RuntimeException {

    public AccountBlockedException() {
        super("Tu cuenta está bloqueada. Escríbenos desde la página de Contacto");
    }
}
