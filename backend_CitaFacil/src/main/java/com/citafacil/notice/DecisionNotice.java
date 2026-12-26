package com.citafacil.notice;

/**
 * Aviso a una persona de una decisión del administrador sobre su negocio o su cuenta.
 * business y reason pueden estar vacíos: depende de la decisión.
 */
public record DecisionNotice(Kind kind, String to, String business, String reason) {

    public enum Kind {
        PUBLISHED, REPUBLISHED, REJECTED, SUSPENDED, BLOCKED, UNBLOCKED
    }

    private static final int MIN_REASON = 10;
    private static final int MAX_REASON = 500;

    // Nadie se queda sin su negocio o sin su cuenta sin saber por qué
    public static String cleanReason(String reason) {
        String clean = reason == null ? "" : reason.strip();
        if (clean.length() < MIN_REASON) {
            throw new IllegalArgumentException("Explica el motivo: se lo enviaremos a la persona");
        }
        if (clean.length() > MAX_REASON) {
            throw new IllegalArgumentException("El motivo no puede tener más de " + MAX_REASON + " caracteres");
        }
        return clean;
    }
}
