package com.citafacil.service;

import com.citafacil.security.PasswordPolicy;
import com.citafacil.security.PasswordChecker;
import com.citafacil.security.JwtService;
import com.citafacil.dto.UserDTO.UserCreateDTO;
import com.citafacil.dto.UserDTO.UserResponseDTO;
import com.citafacil.entity.user.User;
import com.citafacil.entity.verification_code.CodePurpose;
import com.citafacil.repository.UserRepository;
import com.citafacil.security.LoginAttemptService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Registro y contraseñas, siempre con un código enviado al correo.
 * No es transaccional a propósito: el correo se envía cuando los datos ya están guardados.
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private static final String WRONG_CODE = "El código no es correcto o ha caducado. Revísalo o pide otro";

    private final UserService userService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeService codeService;
    private final EmailService emailService;
    private final LoginAttemptService loginAttemptService;
    private final PasswordChecker passwordChecker;
    private final JwtService jwtService;

    public AccountService(
            UserService userService,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            VerificationCodeService codeService,
            EmailService emailService,
            LoginAttemptService loginAttemptService,
            PasswordChecker passwordChecker,
            JwtService jwtService) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.codeService = codeService;
        this.emailService = emailService;
        this.loginAttemptService = loginAttemptService;
        this.passwordChecker = passwordChecker;
        this.jwtService = jwtService;
    }

    // La cuenta queda creada, pero no se puede entrar hasta confirmar el correo
    public UserResponseDTO register(UserCreateDTO dto, String address) {
        // Antes de guardar nada: si no, las cuentas se crearían aunque ya no se envíen correos
        loginAttemptService.registerSignUp(address);
        loginAttemptService.checkEmailAllowed(dto.getEmail(), address);
        UserResponseDTO user = userService.saveUser(dto);
        sendCode(user.getId(), user.getEmail(), CodePurpose.VERIFY_EMAIL, address);
        return user;
    }

    // Pide la contraseña para que nadie pueda llenar de correos a otra persona
    public void resendVerification(String email, String password, String address) {
        loginAttemptService.checkAllowed(email, address);
        User user = userRepository.findByEmail(email).orElse(null);

        if (!passwordChecker.matches(user, password)) {
            loginAttemptService.registerFailure(email, address);
            throw new BadCredentialsException("Credenciales incorrectas");
        }
        if (!user.isEmailVerified()) {
            sendCode(user.getId(), user.getEmail(), CodePurpose.VERIFY_EMAIL, address);
        }
    }

    // Al intentar entrar sin haber confirmado el correo: envía un código si no hay ninguno vigente
    public void sendVerificationIfNeeded(User user, String address) {
        if (!codeService.hasUsable(user.getId(), CodePurpose.VERIFY_EMAIL)) {
            sendCode(user.getId(), user.getEmail(), CodePurpose.VERIFY_EMAIL, address);
        }
    }

    public boolean verifyEmail(User user, String code) {
        if (!codeService.consume(user.getId(), CodePurpose.VERIFY_EMAIL, code)) {
            return false;
        }
        userService.markEmailVerified(user.getId());
        return true;
    }

    public void requestPasswordChange(Long userId, String currentPassword, String address) {
        checkCurrentPassword(userId, currentPassword);
        User user = userService.findUser(userId);
        sendCode(userId, user.getEmail(), CodePurpose.CHANGE_PASSWORD, address);
    }

    // Todo se comprueba antes de gastar el código. Cierra las demás sesiones y devuelve una nueva para esta
    public String changePassword(Long userId, String currentPassword, String newPassword, String code) {
        checkCurrentPassword(userId, currentPassword);
        PasswordPolicy.check(newPassword, userService.findUser(userId).getEmail());

        if (!codeService.consume(userId, CodePurpose.CHANGE_PASSWORD, code)) {
            throw new IllegalArgumentException(WRONG_CODE);
        }
        userService.updatePassword(userId, currentPassword, newPassword);
        return newSession(userId);
    }

    // El código va al correo nuevo: así demuestra que es suyo
    public void requestEmailChange(Long userId, String currentPassword, String newEmail, String address) {
        checkCurrentPassword(userId, currentPassword);
        // Cuenta como un registro: también dice si un correo ya tiene cuenta
        loginAttemptService.registerSignUp(address);
        String email = userService.checkNewEmail(userId, newEmail);

        loginAttemptService.registerEmailSent(email, address);
        emailService.sendCode(email, CodePurpose.CHANGE_EMAIL,
                codeService.create(userId, CodePurpose.CHANGE_EMAIL, email));
    }

    // Cierra las demás sesiones y devuelve una nueva para esta
    public String changeEmail(Long userId, String code) {
        String newEmail = codeService.consumeEmailChange(userId, code)
                .orElseThrow(() -> new IllegalArgumentException(WRONG_CODE));
        String previous = userService.changeEmail(userId, newEmail);

        warnPrevious(previous);
        return newSession(userId);
    }

    private String newSession(Long userId) {
        User user = userService.findUser(userId);
        return jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().name());
    }

    // Aviso al correo anterior, por si no ha sido esa persona. El cambio ya está hecho aunque falle
    private void warnPrevious(String previous) {
        try {
            emailService.sendEmailChanged(previous);
        } catch (MailException e) {
            log.error("No se ha podido avisar del cambio de correo", e);
        }
    }

    // El administrador corrige el correo. Se confirma con un código al entrar
    public void changeEmailByAdmin(Long userId, String newEmail) {
        String previous = userService.changeEmail(userId, newEmail);
        userService.markEmailUnverified(userId);
        warnPrevious(previous);
    }

    // Lo pide el administrador. A diferencia de requestPasswordReset, avisa si el correo no sale
    public void sendPasswordReset(User user, String address) {
        sendCode(user.getId(), user.getEmail(), CodePurpose.RESET_PASSWORD, address);
    }

    public void deleteAccount(Long userId, String currentPassword) {
        checkCurrentPassword(userId, currentPassword);
        userService.eraseAccount(userId);
    }

    // No dice si el correo tiene cuenta. El envío va aparte para que tampoco se note en el tiempo de respuesta
    public void requestPasswordReset(String email, String address) {
        loginAttemptService.registerEmailSent(email, address);

        userRepository.findByEmail(email).ifPresent(user -> Thread.startVirtualThread(() -> {
            try {
                emailService.sendCode(user.getEmail(), CodePurpose.RESET_PASSWORD,
                        codeService.create(user.getId(), CodePurpose.RESET_PASSWORD));
            } catch (RuntimeException e) {
                log.error("No se ha podido enviar el código de recuperación", e);
            }
        }));
    }

    public void resetPassword(String email, String code, String newPassword, String address) {
        loginAttemptService.checkAllowed(email, address);
        PasswordPolicy.check(newPassword, email);
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            passwordChecker.spendTime();
        }

        if (user == null || !codeService.consume(user.getId(), CodePurpose.RESET_PASSWORD, code)) {
            loginAttemptService.registerFailure(email, address);
            throw new IllegalArgumentException(WRONG_CODE);
        }

        userService.resetPassword(user.getId(), newPassword);
        loginAttemptService.registerSuccess(email, address);
    }

    private void checkCurrentPassword(Long userId, String password) {
        loginAttemptService.checkSecretAllowed(userId);
        User user = userService.findUser(userId);

        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            loginAttemptService.registerSecretFailure(userId);
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
    }

    private void sendCode(Long userId, String email, CodePurpose purpose, String address) {
        loginAttemptService.registerEmailSent(email, address);
        emailService.sendCode(email, purpose, codeService.create(userId, purpose));
    }
}
