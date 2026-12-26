package com.citafacil.security;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Qué contraseñas nuevas se admiten. No afecta a las que ya existen. */
public final class PasswordPolicy {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_BYTES = 72;   // BCrypt no admite más
    private static final int MIN_DIFFERENT = 4;
    private static final String SEQUENCES = "01234567890123456789 98765432109876543210 abcdefghijklmnopqrstuvwxyz qwertyuiopasdfghjklzxcvbnm";

    // Las primeras que prueba cualquiera
    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password12", "password123", "passw0rd", "contraseña", "contrasena",
            "contraseña1", "contrasena1", "contraseña123", "contrasena123", "qwerty123", "qwerty1234", "1q2w3e4r",
            "1q2w3e4r5t", "abc12345", "abcd1234", "abc123456", "iloveyou", "teamo123", "tequiero", "tequiero1",
            "barcelona", "barcelona1", "realmadrid", "realmadrid1", "atleticomadrid", "123456789a", "12345678a",
            "a12345678", "a123456789", "admin123", "admin1234", "administrador", "welcome1", "welcome123",
            "hola1234", "hola12345", "holahola", "clave123", "clave1234", "citasencilla", "citasencilla1",
            "estrella", "princesa", "mariposa", "football", "sunshine", "superman", "zaq12wsx");

    private PasswordPolicy() {
    }

    public static void check(String password, String email) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("La contraseña es obligatoria");
        }
        if (password.length() < MIN_LENGTH) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("La contraseña es demasiado larga");
        }

        String lower = password.toLowerCase(Locale.ROOT);
        String mail = email == null ? "" : email.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)
                || lower.chars().distinct().count() < MIN_DIFFERENT
                || SEQUENCES.contains(lower)
                || lower.equals(mail)
                || lower.equals(mail.split("@")[0])) {
            throw new IllegalArgumentException("Esa contraseña es muy fácil de adivinar. Elige otra");
        }
    }
}
