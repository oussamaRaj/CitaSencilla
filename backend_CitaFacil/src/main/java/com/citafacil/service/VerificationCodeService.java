package com.citafacil.service;

import com.citafacil.security.PasswordChecker;
import com.citafacil.entity.verification_code.CodePurpose;
import com.citafacil.entity.verification_code.VerificationCode;
import com.citafacil.repository.VerificationCodeRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Crea y comprueba los códigos que se envían por correo.
 */
@Service
public class VerificationCodeService {

    public static final Duration VALIDITY = Duration.ofMinutes(15);
    private static final int MAX_ATTEMPTS = 5;

    private final VerificationCodeRepository codeRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordChecker passwordChecker;
    private final SecureRandom random = new SecureRandom();

    public VerificationCodeService(
            VerificationCodeRepository codeRepository,
            PasswordEncoder passwordEncoder,
            PasswordChecker passwordChecker) {
        this.codeRepository = codeRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordChecker = passwordChecker;
    }

    // Devuelve el código sin cifrar para enviarlo. No se puede volver a consultar
    @Transactional
    public String create(Long userId, CodePurpose purpose) {
        return create(userId, purpose, null);
    }

    // newEmail: solo para CHANGE_EMAIL, el correo que se quiere poner
    @Transactional
    public String create(Long userId, CodePurpose purpose, String newEmail) {
        // El de recuperar la contraseña se puede pedir sin saber nada de la cuenta: es más largo para que no se acierte
        String code = purpose == CodePurpose.RESET_PASSWORD
                ? String.format("%08d", random.nextInt(100_000_000))
                : String.format("%06d", random.nextInt(1_000_000));

        VerificationCode saved = codeRepository.findByUserIdAndPurpose(userId, purpose)
                .orElseGet(() -> new VerificationCode(userId, purpose));
        saved.renew(passwordEncoder.encode(code), Instant.now().plus(VALIDITY), newEmail);
        codeRepository.save(saved);

        return code;
    }

    // ¿Tiene un código que todavía se puede usar?
    @Transactional(readOnly = true)
    public boolean hasUsable(Long userId, CodePurpose purpose) {
        return codeRepository.findByUserIdAndPurpose(userId, purpose)
                .filter(this::isUsable)
                .isPresent();
    }

    // Comprueba el código y lo gasta. Tras 5 fallos hay que pedir otro
    @Transactional
    public boolean consume(Long userId, CodePurpose purpose, String code) {
        return use(userId, purpose, code).isPresent();
    }

    // Igual que consume, pero devuelve el correo nuevo que confirma ese código
    @Transactional
    public Optional<String> consumeEmailChange(Long userId, String code) {
        return use(userId, CodePurpose.CHANGE_EMAIL, code).map(VerificationCode::getNewEmail);
    }

    private Optional<VerificationCode> use(Long userId, CodePurpose purpose, String code) {
        VerificationCode saved = codeRepository.findByUserIdAndPurpose(userId, purpose)
                .filter(this::isUsable)
                .orElse(null);

        if (saved == null || code == null || codeRepository.useAttempt(saved.getId(), MAX_ATTEMPTS) == 0) {
            passwordChecker.spendTime();
            return Optional.empty();
        }
        boolean used = passwordEncoder.matches(code.trim(), saved.getCodeHash())
                && codeRepository.consume(saved.getId(), saved.getCodeHash()) == 1;
        return used ? Optional.of(saved) : Optional.empty();
    }

    private boolean isUsable(VerificationCode code) {
        return code.getAttempts() < MAX_ATTEMPTS && code.getExpiresAt().isAfter(Instant.now());
    }
}
