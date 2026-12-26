package com.citafacil.security;

import com.citafacil.entity.user.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Comprueba contraseñas y códigos tardando lo mismo exista o no la cuenta.
 * Si no, midiendo el tiempo se podría averiguar quién está registrado.
 */
@Component
public class PasswordChecker {

    private final PasswordEncoder passwordEncoder;
    private final String nobody;

    public PasswordChecker(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.nobody = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** user puede ser null: entonces nunca coincide. */
    public boolean matches(User user, String password) {
        if (user == null) {
            spendTime();
            return false;
        }
        return password != null && passwordEncoder.matches(password, user.getPassword());
    }

    public void spendTime() {
        passwordEncoder.matches("nadie", nobody);
    }
}
