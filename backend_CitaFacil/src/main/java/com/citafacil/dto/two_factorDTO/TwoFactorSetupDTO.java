package com.citafacil.dto.two_factorDTO;

/**
 * Clave para la aplicación del móvil. Solo se envía una vez, al activarla.
 */
public record TwoFactorSetupDTO(String secret, String uri) {
}
