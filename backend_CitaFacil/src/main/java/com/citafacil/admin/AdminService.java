package com.citafacil.admin;

import com.citafacil.admin.AdminDTO.*;
import com.citafacil.dto.UserDTO.UserUpdateDTO;
import com.citafacil.dto.appointmentDTO.AppointmentResponseDTO;
import com.citafacil.dto.businessDTO.AdminBusinessResponseDTO;
import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.business.SubscriptionStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.notice.DecisionNotice;
import com.citafacil.repository.*;
import com.citafacil.security.LoginAttemptService;
import com.citafacil.service.AccountService;
import com.citafacil.service.UserService;
import com.citafacil.support.SupportMessageRepository;
import org.springframework.data.domain.Limit;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class AdminService {

    private static final int MAX_USERS = 50;
    private static final int MAX_FREE_MONTHS = 12;

    private final UserRepository users;
    private final BusinessRepository businesses;
    private final AppointmentRepository appointments;
    private final OfferedServiceRepository services;
    private final ProfessionalRepository professionals;
    private final AdminActionRepository actions;
    private final SupportMessageRepository messages;
    private final UserService userService;
    private final AccountService accountService;
    private final LoginAttemptService loginAttempts;
    private final ApplicationEventPublisher events;

    public AdminService(
            UserRepository users,
            BusinessRepository businesses,
            AppointmentRepository appointments,
            OfferedServiceRepository services,
            ProfessionalRepository professionals,
            AdminActionRepository actions,
            SupportMessageRepository messages,
            UserService userService,
            AccountService accountService,
            LoginAttemptService loginAttempts,
            ApplicationEventPublisher events) {
        this.users = users;
        this.businesses = businesses;
        this.appointments = appointments;
        this.services = services;
        this.professionals = professionals;
        this.actions = actions;
        this.messages = messages;
        this.userService = userService;
        this.accountService = accountService;
        this.loginAttempts = loginAttempts;
        this.events = events;
    }

    public Summary summary() {
        LocalDate today = LocalDate.now();
        return new Summary(
                users.countActive(Role.CLIENTE),
                users.countActive(Role.BUSINESS_OWNER),
                appointments.countByAppointmentDateBetweenAndStatusNot(today, today, AppointmentStatus.CANCELLED),
                appointments.countByAppointmentDateBetweenAndStatusNot(
                        today, today.plusDays(6), AppointmentStatus.CANCELLED),
                messages.countByResolvedFalse());
    }

    public List<UserRow> findUsers(String search) {
        // % y _ significan "cualquier cosa" en la búsqueda: se quitan
        String text = search.trim().toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", "");
        String phone = text.replaceAll("[\\s().-]", "");
        return users.search("%" + text + "%", phone.matches("\\+?\\d{3,}") ? "%" + phone + "%" : "", Limit.of(MAX_USERS))
                .stream().map(UserRow::from).toList();
    }

    @Transactional(readOnly = true)
    public UserDetail getUser(Long id) {
        User user = userService.findUser(id);
        return new UserDetail(
                UserRow.from(user),
                businesses.findByOwnerId(id).stream().map(AdminBusinessResponseDTO::from).toList(),
                appointments.findByClientId(id).stream()
                        .sorted(Comparator.comparing(Appointment::getAppointmentDate)
                                .thenComparing(Appointment::getStartTime).reversed())
                        .map(AppointmentResponseDTO::from)
                        .toList());
    }

    public UserRow updateProfile(Long id, String name, String phone) {
        UserUpdateDTO changes = new UserUpdateDTO();
        changes.setName(name);
        changes.setPhone(phone);
        userService.updateUser(id, changes);
        return row(id);
    }

    /**
     * Corrige el correo de una persona. Queda sin confirmar: al entrar se le pide un código
     * que llega al correo nuevo. Así un correo mal escrito no le da la cuenta a otro.
     */
    @Transactional
    public UserRow changeEmail(Long id, String email) {
        User user = findManaged(id);
        String clean = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        accountService.changeEmailByAdmin(user.getId(), clean);
        return row(id);
    }

    public UserRow verifyEmail(Long id) {
        findManaged(id);
        userService.markEmailVerified(id);
        return row(id);
    }

    public void sendPasswordReset(Long id, String address) {
        User user = findManaged(id);
        if (user.isBlocked()) {
            throw new IllegalArgumentException("La cuenta está bloqueada. Desbloquéala antes");
        }
        loginAttempts.unlock(id, user.getEmail());
        accountService.sendPasswordReset(user, address);
    }

    @Transactional
    public UserRow setBlocked(Long id, boolean blocked, String reason) {
        User user = findManaged(id);
        String cleanReason = blocked ? DecisionNotice.cleanReason(reason) : null;
        user.setBlocked(blocked);
        if (blocked) {
            user.closeSessions();
        } else {
            loginAttempts.unlock(id, user.getEmail());
        }
        events.publishEvent(new DecisionNotice(
                blocked ? DecisionNotice.Kind.BLOCKED : DecisionNotice.Kind.UNBLOCKED, user.getEmail(), null, cleanReason));
        return UserRow.from(users.save(user));
    }

    public void erase(Long id) {
        findManaged(id);
        userService.eraseAccount(id);
    }

    @Transactional
    public AdminBusinessResponseDTO setFreeUntil(Long id, LocalDate date) {
        Business business = findBusiness(id);
        LocalDate today = LocalDate.now();

        if (business.subscriptionStatus(today) == SubscriptionStatus.FREE) {
            throw new IllegalArgumentException("Ahora es gratis para todos y no caduca");
        }
        if (business.getTrialEndsOn() == null) {
            throw new IllegalArgumentException("Aprueba antes el negocio");
        }
        if (business.getBillingState() != BillingState.NONE) {
            throw new IllegalArgumentException("Este negocio ya paga con Stripe. El cobro se cambia en Stripe");
        }
        if (date == null || date.isBefore(today) || date.isAfter(today.plusMonths(MAX_FREE_MONTHS))) {
            throw new IllegalArgumentException("Elige un día entre hoy y dentro de un año");
        }
        business.setTrialEndsOn(date);
        return AdminBusinessResponseDTO.from(businesses.save(business));
    }

    @Transactional
    public AdminBusinessResponseDTO changeOwner(Long id, String email) {
        Business business = findBusiness(id);
        User previous = business.getOwner();
        User next = users.findByEmail(email == null ? "" : email.trim().toLowerCase(Locale.ROOT))
                .filter(user -> user.isEmailVerified() && !user.isBlocked())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No hay ninguna cuenta activa con ese correo. Tiene que registrarse antes"));

        if (next.getId().equals(previous.getId())) {
            throw new IllegalArgumentException("Esa persona ya es la dueña");
        }
        if (business.getBillingState() != BillingState.NONE) {
            throw new IllegalArgumentException("El dueño actual tiene que darse de baja antes: la suscripción va con su tarjeta");
        }

        business.setOwner(next);
        // Las facturas anteriores son del otro dueño: el nuevo empieza de cero en Stripe
        business.setStripeCustomerId(null);
        businesses.saveAndFlush(business);

        boolean published = business.getStatus() == BusinessStatus.APPROVED || business.getStatus() == BusinessStatus.SUSPENDED;
        if (published && next.getRole() == Role.CLIENTE) {
            next.setRole(Role.BUSINESS_OWNER);
        }
        if (previous.getRole() == Role.BUSINESS_OWNER && businesses.findByOwnerId(previous.getId()).stream()
                .noneMatch(b -> b.getStatus() == BusinessStatus.APPROVED || b.getStatus() == BusinessStatus.SUSPENDED)) {
            previous.setRole(Role.CLIENTE);
        }
        return AdminBusinessResponseDTO.from(business);
    }

    @Transactional(readOnly = true)
    public List<ActionRow> actions() {
        return actions.findTop100ByOrderByIdDesc().stream()
                .map(action -> new ActionRow(
                        action.getId(),
                        users.findById(action.getAdminId()).map(User::getName).orElse(null),
                        action.getAction(),
                        action.getTargetType(),
                        action.getTargetId(),
                        describe(action),
                        action.getDetail(),
                        action.getCreatedAt()))
                .toList();
    }

    // El nombre se busca al leer. Si ya no existe, no hay nombre
    private String describe(AdminAction action) {
        if (action.getTargetType() == null) {
            return null;
        }
        Long id = action.getTargetId();
        Optional<String> name = switch (action.getTargetType()) {
            case USER -> users.findById(id).map(User::getName);
            case BUSINESS -> businesses.findById(id).map(Business::getName);
            case SERVICE -> services.findById(id).map(s -> nameIn(s.getName(), s.getBusiness()));
            case PROFESSIONAL -> professionals.findById(id).map(p -> nameIn(p.getName(), p.getBusiness()));
            case APPOINTMENT -> appointments.findById(id).map(a -> nameIn(a.contactName(), a.getBusiness()));
        };
        return name.orElse(null);
    }

    private String nameIn(String name, Business business) {
        return name + ", " + business.getName();
    }

    // Nadie toca desde aquí la cuenta de un administrador, tampoco la suya: para eso están sus Ajustes
    private User findManaged(Long id) {
        User user = userService.findUser(id);
        if (user.getRole() == Role.ADMIN) {
            throw new IllegalArgumentException("La cuenta de un administrador no se cambia desde aquí");
        }
        return user;
    }

    private Business findBusiness(Long id) {
        return businesses.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    private UserRow row(Long id) {
        return UserRow.from(userService.findUser(id));
    }
}
