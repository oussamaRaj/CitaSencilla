package com.citafacil.service;

import com.citafacil.support.SupportMessageRepository;
import com.citafacil.security.PasswordPolicy;
import com.citafacil.dto.UserDTO.UserCreateDTO;
import com.citafacil.dto.UserDTO.UserResponseDTO;
import com.citafacil.dto.UserDTO.UserUpdateDTO;
import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.excepcion.UserNotFoundException;
import com.citafacil.notice.AppointmentNotifier;
import com.citafacil.notice.NoticeKind;
import com.citafacil.repository.AppointmentRepository;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.UserRepository;
import com.citafacil.repository.VerificationCodeRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService {

    private static final String EMAIL_FORMAT = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$";
    private static final int MAX_NAME = 80;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeRepository codeRepository;
    private final SupportMessageRepository messageRepository;
    private final BusinessRepository businessRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentNotifier notifier;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            VerificationCodeRepository codeRepository,
            SupportMessageRepository messageRepository,
            BusinessRepository businessRepository,
            AppointmentRepository appointmentRepository,
            AppointmentNotifier notifier) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.codeRepository = codeRepository;
        this.messageRepository = messageRepository;
        this.businessRepository = businessRepository;
        this.appointmentRepository = appointmentRepository;
        this.notifier = notifier;
    }

    private void validateUserProfile(User user) {

        if (user == null) {
            throw new IllegalArgumentException("Los datos del usuario son obligatorios");
        }

        checkName(user.getName());

        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new IllegalArgumentException("El email es obligatorio");
        }

        if (!user.getEmail().matches(EMAIL_FORMAT)) {
            throw new IllegalArgumentException("El formato del email no es válido");
        }
    }

    // El nombre sale en los correos que enviamos a otras personas: sin enlaces
    static void checkName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre es obligatorio");
        }
        if (name.trim().length() > MAX_NAME) {
            throw new IllegalArgumentException("El nombre es demasiado largo");
        }
        checkNoLinks(name);
    }

    // También vale para el nombre de un negocio, de un servicio o de un profesional: todos salen en los correos
    static void checkNoLinks(String name) {
        if (name.contains("://") || name.toLowerCase(Locale.ROOT).contains("www.")) {
            throw new IllegalArgumentException("El nombre no puede llevar enlaces");
        }
    }

    //Comprobar si el usuario existe segun su email
    public boolean existsByEmail(String email) {
        return userRepository.findByEmail(email).isPresent();
    }

    @Transactional
    public UserResponseDTO saveUser(UserCreateDTO dto) {

        if (dto == null) {
            throw new IllegalArgumentException("Los datos del usuario son obligatorios");
        }

        // Si alguien dejó a medias el registro con este correo, se empieza de nuevo.
        // Así nadie puede bloquear un correo que no es suyo
        Optional<User> existing = dto.getEmail() == null
                ? Optional.empty()
                : userRepository.findByEmail(dto.getEmail());

        if (existing.filter(user -> !user.isUnfinishedSignUp()).isPresent()) {
            throw new IllegalArgumentException("El email ya está registrado");
        }

        User user = existing.orElseGet(User::new);
        user.setName(dto.getName());
        user.setEmail(dto.getEmail());
        user.setPassword(dto.getPassword());
        user.setRole(Role.CLIENTE);
        user.setEmailVerified(false);

        validateUser(user);

        user.setPassword(passwordEncoder.encode(user.getPassword()));

        User savedUser = userRepository.save(user);

        return convertToUserResponseDTO(savedUser);
    }

    private UserResponseDTO convertToUserResponseDTO(User user) {

        UserResponseDTO dto = new UserResponseDTO();

        dto.setId(user.getId());
        dto.setName(user.getName());
        dto.setEmail(user.getEmail());
        dto.setPhone(user.getPhone());
        dto.setRole(user.getRole().name());

        return dto;
    }

    //Listar todos usuarios
    public List<UserResponseDTO> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(this::convertToUserResponseDTO)
                .toList();
    }

    //Obtener usurio por su id
    public Optional<UserResponseDTO> getUserById(Long id) {
        return userRepository.findById(id)
                .map(this::convertToUserResponseDTO);
    }

    //Eliminar usuario mediante su id
    @Transactional
    public void deleteUser(Long id) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));

        userRepository.delete(user);
    }

    @Transactional
    public UserResponseDTO updateUser(Long id, UserUpdateDTO dto) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        if (dto == null) {
            throw new IllegalArgumentException("Los datos del usuario son obligatorios");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException    ("Usuario no encontrado"));

        checkName(dto.getName());

        // Cambiarlo aquí se saltaría la comprobación del correo: va por AccountService
        if (dto.getEmail() != null && !dto.getEmail().equals(user.getEmail())) {
            throw new IllegalArgumentException("Para cambiar el correo hace falta un código");
        }

        user.setName(dto.getName().trim());
        user.setPhone(cleanPhone(dto.getPhone()));

        return convertToUserResponseDTO(userRepository.save(user));
    }

    // Opcional. Se guarda sin espacios ni guiones: +34600111222
    static String cleanPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String clean = phone.replaceAll("[\\s().-]", "");
        if (!clean.matches("\\+?\\d{9,15}")) {
            throw new IllegalArgumentException("El teléfono no es válido");
        }
        return clean;
    }

    public String cleanEmail(String email) {
        String clean = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);

        if (clean.length() > 255 || !clean.matches(EMAIL_FORMAT)) {
            throw new IllegalArgumentException("El formato del email no es válido");
        }
        return clean;
    }

    // El correo tal y como se guarda. Falla si no es válido o ya lo usa otra persona
    public String checkNewEmail(Long id, String email) {
        String clean = cleanEmail(email);

        if (clean.equals(findUser(id).getEmail())) {
            throw new IllegalArgumentException("Ese ya es tu correo");
        }
        if (userRepository.findByEmail(clean).filter(user -> !user.isUnfinishedSignUp()).isPresent()) {
            throw new IllegalArgumentException("El email ya está registrado");
        }
        return clean;
    }

    // Tras comprobar el código enviado al correo nuevo. Devuelve el anterior
    @Transactional
    public String changeEmail(Long id, String newEmail) {
        checkNewEmail(id, newEmail);

        // Un registro sin confirmar con ese correo no es de nadie: nunca ha podido entrar
        userRepository.findByEmail(newEmail).ifPresent(unconfirmed -> {
            codeRepository.deleteByUserId(unconfirmed.getId());
            userRepository.delete(unconfirmed);
            userRepository.flush();
        });

        User user = findUser(id);
        String previous = user.getEmail();
        user.setEmail(newEmail);
        user.closeSessions();
        user.setEmailVerified(true);
        userRepository.save(user);
        return previous;
    }

    /**
     * Borra los datos personales y cancela las citas que quedaban. La fila se queda, sin datos,
     * porque el negocio conserva su historial de citas.
     */
    @Transactional
    public void eraseAccount(Long id) {
        User user = findUser(id);

        if (user.getRole() == Role.ADMIN) {
            throw new IllegalArgumentException("La cuenta de administrador no se puede eliminar desde aquí");
        }
        if (businessRepository.findByOwnerId(id).stream()
                .anyMatch(business -> business.getStatus() != BusinessStatus.REJECTED)) {
            throw new IllegalArgumentException(
                    "Tienes un negocio en CitaSencilla. Escríbenos para darlo de baja antes de eliminar la cuenta");
        }

        LocalDateTime now = LocalDateTime.now();
        for (Appointment appointment : appointmentRepository.findByClientId(id)) {
            boolean open = appointment.getStatus() == AppointmentStatus.PENDING
                    || appointment.getStatus() == AppointmentStatus.CONFIRMED;
            if (open && appointment.getAppointmentDate().atTime(appointment.getStartTime()).isAfter(now)) {
                appointment.setStatus(AppointmentStatus.CANCELLED);
                notifier.publish(NoticeKind.CANCELLED_BY_CLIENT, appointment);
            }
        }

        codeRepository.deleteByUserId(id);
        messageRepository.deleteByUserId(id);
        user.setName("Cuenta eliminada");
        user.setEmail(UUID.randomUUID() + "@eliminada.invalid");
        user.setPhone(null);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setEmailVerified(false);
        user.setTotpSecret(null);
        user.setTotpPendingSecret(null);
        user.setBlocked(true);
        userRepository.save(user);
    }

    private void validateUser(User user) {
        validateUserProfile(user);

        PasswordPolicy.check(user.getPassword(), user.getEmail());

        if (user.getRole() == null) {
            throw new IllegalArgumentException("El rol es obligatorio");
        }
    }

    @Transactional
    public void updatePassword(Long id, String currentPassword, String newPassword) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("La contraseña actual es obligatoria");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
        PasswordPolicy.check(newPassword, user.getEmail());

        user.setPassword(passwordEncoder.encode(newPassword));
        user.closeSessions();

        userRepository.save(user);
    }

    public User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));
    }

    @Transactional
    public void markEmailVerified(Long id) {
        User user = findUser(id);
        user.setEmailVerified(true);
        userRepository.save(user);
    }

    @Transactional
    public void markEmailUnverified(Long id) {
        User user = findUser(id);
        user.setEmailVerified(false);
        // Los códigos pedidos con el correo anterior ya no valen
        codeRepository.deleteByUserId(id);
        userRepository.save(user);
    }

    // Tras comprobar el código del correo, que también demuestra que el correo es suyo
    @Transactional
    public void resetPassword(Long id, String newPassword) {
        User user = findUser(id);
        PasswordPolicy.check(newPassword, user.getEmail());
        user.setPassword(passwordEncoder.encode(newPassword));
        user.closeSessions();
        user.setEmailVerified(true);
        userRepository.save(user);
    }
}
