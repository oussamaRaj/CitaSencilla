package com.citafacil.security;

import com.citafacil.dto.two_factorDTO.TwoFactorSetupDTO;
import com.citafacil.entity.user.User;
import com.citafacil.excepcion.UserNotFoundException;
import com.citafacil.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Código de verificación del móvil para la cuenta de administrador.
 * Se activa en dos pasos para que nadie se quede fuera: primero se crea la clave
 * y solo se exige cuando se ha comprobado que la aplicación del móvil funciona.
 */
@Service
public class TwoFactorService {

    private static final String WRONG_CODE = "El código no es correcto. Espera al siguiente y vuelve a probar";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final LoginAttemptService loginAttemptService;
    private final BusinessAccess businessAccess;

    public TwoFactorService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            TotpService totpService,
            LoginAttemptService loginAttemptService,
            BusinessAccess businessAccess) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.totpService = totpService;
        this.loginAttemptService = loginAttemptService;
        this.businessAccess = businessAccess;
    }

    public boolean isEnabled() {
        return currentUser().getTotpSecret() != null;
    }

    @Transactional
    public TwoFactorSetupDTO setup(String password) {
        User user = currentUser();
        checkDisabled(user);
        checkPassword(user, password);

        String secret = totpService.newSecret();
        user.setTotpPendingSecret(secret);
        userRepository.save(user);

        return new TwoFactorSetupDTO(secret, totpService.toUri(secret, user.getEmail()));
    }

    @Transactional
    public void enable(String code) {
        User user = currentUser();
        checkDisabled(user);

        if (user.getTotpPendingSecret() == null) {
            throw new IllegalArgumentException("Primero hay que crear la clave");
        }

        Long step = totpService.findStep(user.getTotpPendingSecret(), code, Instant.now());
        if (step == null) {
            throw new IllegalArgumentException(WRONG_CODE);
        }

        user.setTotpSecret(user.getTotpPendingSecret());
        user.setTotpPendingSecret(null);
        user.setTotpLastStep(step);
        userRepository.save(user);
    }

    // Pide la contraseña y un código: con la sesión abierta no basta para quitar la protección
    @Transactional
    public void disable(String password, String code) {
        User user = currentUser();
        checkPassword(user, password);

        if (!isValidCode(user, code)) {
            throw new IllegalArgumentException(WRONG_CODE);
        }

        user.setTotpSecret(null);
        user.setTotpLastStep(null);
        userRepository.save(user);
    }

    /**
     * Comprueba el código de una cuenta que ya lo tiene activado y lo gasta.
     * El límite de intentos es por cuenta, aunque se pruebe desde varias direcciones.
     */
    @Transactional
    public boolean isValidCode(User user, String code) {
        loginAttemptService.checkSecretAllowed(user.getId());

        Long step = totpService.findStep(user.getTotpSecret(), code, Instant.now());

        if (step == null || userRepository.useTotpStep(user.getId(), step) == 0) {
            loginAttemptService.registerSecretFailure(user.getId());
            return false;
        }

        loginAttemptService.registerSecretSuccess(user.getId());
        return true;
    }

    private void checkPassword(User user, String password) {
        loginAttemptService.checkSecretAllowed(user.getId());

        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            loginAttemptService.registerSecretFailure(user.getId());
            throw new IllegalArgumentException("La contraseña no es correcta");
        }
    }

    private void checkDisabled(User user) {
        if (user.getTotpSecret() != null) {
            throw new IllegalArgumentException("El código de verificación ya está activado");
        }
    }

    private User currentUser() {
        return userRepository.findById(businessAccess.currentUserId())
                .orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));
    }
}
