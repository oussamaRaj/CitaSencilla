package com.citafacil.security;

import java.util.HexFormat;
import java.net.UnknownHostException;
import java.net.InetAddress;
import com.citafacil.excepcion.TooManyLoginAttemptsException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita los intentos fallidos de inicio de sesión durante 15 minutos.
 * Los contadores están en memoria: se pierden al reiniciar y no se comparten
 * entre varias instancias del backend.
 */
@Service
public class LoginAttemptService {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_PER_ACCOUNT = 5;   // misma dirección y mismo email
    private static final int MAX_PER_ADDRESS = 50;  // misma dirección, cualquier email
    private static final int MAX_EMAILS_PER_ACCOUNT = 5;
    private static final int MAX_EMAILS_PER_ADDRESS = 20;
    private static final int MAX_EMAILS_PER_ACCOUNT_AND_DAY = 20;
    private static final int MAX_SIGN_UPS_PER_ADDRESS = 20;
    private static final int MAX_BOOKINGS_PER_USER = 10;
    private static final int MAX_SUPPORT_PER_ADDRESS = 5;
    private static final int MAX_RECEIPTS_PER_EMAIL_AND_DAY = 3;
    private static final Duration DAY = Duration.ofDays(1);
    private static final int CLEANUP_SIZE = 10_000;

    private record Attempts(int count, Instant expiresAt) {
    }

    private final Map<String, Attempts> failures = new ConcurrentHashMap<>();

    // Se cuenta antes de comprobar la contraseña. Si se contara después, mil intentos a la vez pasarían todos
    public void startAttempt(String email, String address) {
        countOrStop(accountKey(email, address), MAX_PER_ACCOUNT);
        if (!tryCount(network(address), MAX_PER_ADDRESS, WINDOW)) {
            giveBack(accountKey(email, address));
            throw new TooManyLoginAttemptsException();
        }
    }

    // La contraseña era buena, aunque falte algún código: ese intento no cuenta
    public void attemptWasRight(String email, String address) {
        giveBack(accountKey(email, address));
        giveBack(network(address));
    }

    public void registerSuccess(String email, String address) {
        failures.remove(accountKey(email, address));
    }

    // Lo pide el administrador: la persona puede volver a probar ya, desde cualquier dirección
    public void unlock(Long userId, String email) {
        String suffix = "|" + email.toLowerCase(Locale.ROOT);
        failures.keySet().removeIf(key -> key.endsWith(suffix) || key.equals(secretKey(userId)));
    }

    // Contraseñas y códigos de una cuenta concreta, sin importar desde dónde se prueben.
    // Solo llega aquí quien ya tiene la contraseña o una sesión abierta.
    public void startSecretAttempt(Long userId) {
        countOrStop(secretKey(userId), MAX_PER_ACCOUNT);
    }

    public void secretAttemptWasRight(Long userId) {
        giveBack(secretKey(userId));
    }

    public void registerSecretSuccess(Long userId) {
        failures.remove(secretKey(userId));
    }

    // Impide pedir más correos con código si ya se han pedido demasiados
    public void checkEmailAllowed(String email, String address) {
        String account = String.valueOf(email).toLowerCase(Locale.ROOT);

        if (count("correo|" + account) >= MAX_EMAILS_PER_ACCOUNT
                || count("correo-dia|" + account) >= MAX_EMAILS_PER_ACCOUNT_AND_DAY
                || count("correo-red|" + network(address)) >= MAX_EMAILS_PER_ADDRESS) {
            throw new TooManyLoginAttemptsException();
        }
    }

    // Lo comprueba y lo cuenta
    public void registerEmailSent(String email, String address) {
        checkEmailAllowed(email, address);
        String account = String.valueOf(email).toLowerCase(Locale.ROOT);
        countOrStop("correo|" + account, MAX_EMAILS_PER_ACCOUNT);
        countOrStop("correo-red|" + network(address), MAX_EMAILS_PER_ADDRESS);
        if (!tryCount("correo-dia|" + account, MAX_EMAILS_PER_ACCOUNT_AND_DAY, DAY)) {
            throw new TooManyLoginAttemptsException();
        }
    }

    // Cada intento de registro cuenta, también los que fallan: dicen si un correo ya tiene cuenta
    public void registerSignUp(String address) {
        countOrStop("registro|" + network(address), MAX_SIGN_UPS_PER_ADDRESS);
    }

    // Reservas y cambios de hora de un cliente: cada uno envía correos
    public void registerBooking(Long userId) {
        countOrStop("reserva|" + userId, MAX_BOOKINGS_PER_USER);
    }

    public void registerSupport(String address) {
        countOrStop("soporte|" + network(address), MAX_SUPPORT_PER_ADDRESS);
    }

    // "Hemos recibido tu aviso" puede ir a un correo que no es de quien escribe: pocos al día, desde donde sea
    public boolean allowReceipt(String email) {
        return tryCount("acuse|" + email.toLowerCase(Locale.ROOT), MAX_RECEIPTS_PER_EMAIL_AND_DAY, DAY);
    }

    private void countOrStop(String key, int max) {
        if (!tryCount(key, max, WINDOW)) {
            throw new TooManyLoginAttemptsException();
        }
    }

    private String secretKey(Long userId) {
        return "usuario|" + userId;
    }

    private int count(String key) {
        Attempts attempts = failures.get(key);
        return attempts == null || !attempts.expiresAt().isAfter(Instant.now())
                ? 0
                : attempts.count();
    }

    // Mira el límite y suma en un solo paso: dos peticiones a la vez no pueden usar el mismo hueco
    private boolean tryCount(String key, int max, Duration window) {
        Instant now = Instant.now();
        boolean[] counted = {false};
        if (failures.size() > CLEANUP_SIZE) {
            failures.values().removeIf(attempts -> !attempts.expiresAt().isAfter(now));
        }
        failures.compute(key, (k, attempts) -> {
            boolean first = attempts == null || !attempts.expiresAt().isAfter(now);
            counted[0] = first || attempts.count() < max;
            if (!counted[0]) {
                return attempts;
            }
            return first ? new Attempts(1, now.plus(window)) : new Attempts(attempts.count() + 1, attempts.expiresAt());
        });
        return counted[0];
    }

    private void giveBack(String key) {
        failures.computeIfPresent(key, (k, attempts) ->
                attempts.count() <= 1 ? null : new Attempts(attempts.count() - 1, attempts.expiresAt()));
    }

    private String accountKey(String email, String address) {
        return network(address) + "|" + String.valueOf(email).toLowerCase(Locale.ROOT);
    }

    // Con IPv6 cada casa tiene millones de direcciones: cuentan todas como una (los primeros 64 bits)
    static String network(String address) {
        if (address == null || !address.contains(":")) {
            return address;
        }
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            return bytes.length == 16 ? HexFormat.of().formatHex(bytes, 0, 8) : address;
        } catch (UnknownHostException e) {
            return address;
        }
    }
}
