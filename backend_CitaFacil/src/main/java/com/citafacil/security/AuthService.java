
package com.citafacil.security;

import com.citafacil.entity.user.User;
import com.citafacil.excepcion.AccountBlockedException;
import com.citafacil.excepcion.EmailNotVerifiedException;
import com.citafacil.excepcion.TwoFactorException;
import com.citafacil.repository.UserRepository;
import com.citafacil.service.AccountService;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordChecker passwordChecker;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;
    private final TwoFactorService twoFactorService;
    private final AccountService accountService;

    public AuthService(
            UserRepository userRepository,
            PasswordChecker passwordChecker,
            JwtService jwtService,
            LoginAttemptService loginAttemptService,
            TwoFactorService twoFactorService,
            AccountService accountService) {

        this.userRepository = userRepository;
        this.passwordChecker = passwordChecker;
        this.jwtService = jwtService;
        this.loginAttemptService = loginAttemptService;
        this.twoFactorService = twoFactorService;
        this.accountService = accountService;
    }

    public String login(String email, String password, String emailCode, String code, String address) {

        loginAttemptService.checkAllowed(email, address);

        User user = userRepository.findByEmail(email).orElse(null);

        if (!passwordChecker.matches(user, password)) {

            loginAttemptService.registerFailure(email, address);
            throw new BadCredentialsException("Credenciales incorrectas");
        }

        if (user.isBlocked()) {
            throw new AccountBlockedException();
        }

        // Primera entrada: hay que demostrar que el correo es suyo
        if (!user.isEmailVerified()) {
            if (emailCode == null || emailCode.isBlank()) {
                accountService.sendVerificationIfNeeded(user, address);
                throw new EmailNotVerifiedException("Escribe el código que te hemos enviado por correo");
            }
            if (!accountService.verifyEmail(user, emailCode)) {
                throw new EmailNotVerifiedException("El código no es correcto o ha caducado. Revísalo o pide otro");
            }
        }

        if (user.getTotpSecret() != null) {
            if (code == null || code.isBlank()) {
                throw new TwoFactorException("Escribe el código de tu móvil");
            }
            if (!twoFactorService.isValidCode(user, code)) {
                throw new TwoFactorException("El código no es correcto. Espera al siguiente y vuelve a probar");
            }
        }

        loginAttemptService.registerSuccess(email, address);

        return jwtService.generateToken(
                user.getId(),
                user.getEmail(),
                user.getRole().name()
        );
    }
}
