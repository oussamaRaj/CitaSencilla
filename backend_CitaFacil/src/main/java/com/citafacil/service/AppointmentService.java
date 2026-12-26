
package com.citafacil.service;

import com.citafacil.security.LoginAttemptService;
import com.citafacil.dto.appointmentDTO.AppointmentDTO;
import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.entity.professional.Professional;
import com.citafacil.entity.user.User;
import com.citafacil.entity.working_hours.WorkingHours;

import com.citafacil.notice.AppointmentNotifier;
import com.citafacil.notice.NoticeKind;
import com.citafacil.repository.AppointmentRepository;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.ClosedPeriodRepository;
import com.citafacil.repository.OfferedServiceRepository;
import com.citafacil.repository.ProfessionalRepository;
import com.citafacil.repository.UserRepository;
import com.citafacil.repository.WorkingHoursRepository;

import com.citafacil.security.BusinessAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class AppointmentService {

    // Cada cuántos minutos se ofrece una hora de inicio
    private static final int SLOT_STEP_MINUTES = 30;

    // Para que un cliente no pueda llenar la agenda de un negocio
    private static final int MAX_OPEN_PER_CLIENT = 5;
    private static final int MAX_MONTHS_AHEAD = 6;
    // El negocio puede apuntar más lejos, pero no en el año 9999 por una errata
    private static final int MAX_YEARS_AHEAD = 2;

    private final AppointmentRepository appointmentRepository;
    private final BusinessRepository businessRepository;
    private final OfferedServiceRepository offeredServiceRepository;
    private final UserRepository userRepository;
    private final WorkingHoursRepository workingHoursRepository;
    private final ProfessionalRepository professionalRepository;
    private final BusinessAccess businessAccess;
    private final AppointmentNotifier notifier;
    private final LoginAttemptService loginAttemptService;
    private final ClosedPeriodRepository closedPeriodRepository;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            BusinessRepository businessRepository,
            OfferedServiceRepository offeredServiceRepository,
            UserRepository userRepository,
            WorkingHoursRepository workingHoursRepository,
            ProfessionalRepository professionalRepository,
            BusinessAccess businessAccess,
            AppointmentNotifier notifier,
            LoginAttemptService loginAttemptService,
            ClosedPeriodRepository closedPeriodRepository
    ) {
        this.appointmentRepository = appointmentRepository;
        this.businessRepository = businessRepository;
        this.offeredServiceRepository = offeredServiceRepository;
        this.userRepository = userRepository;
        this.workingHoursRepository = workingHoursRepository;
        this.professionalRepository = professionalRepository;
        this.businessAccess = businessAccess;
        this.notifier = notifier;
        this.loginAttemptService = loginAttemptService;
        this.closedPeriodRepository = closedPeriodRepository;
    }

    @Transactional
    public Appointment saveAppointment(Appointment appointment) {
        User client = new User();
        client.setId(businessAccess.currentUserId());

        userRepository.lockById(client.getId());
        appointment.setId(null);
        appointment.setClient(client);
        appointment.setStatus(AppointmentStatus.PENDING);

        validateAppointment(appointment, null);
        limitClient(appointment, true);

        // Solo afecta a las reservas nuevas: las que ya existen se pueden cambiar y atender
        if (!appointment.getBusiness().acceptsBookings(LocalDate.now())) {
            throw new IllegalArgumentException("El negocio no acepta reservas nuevas en este momento");
        }
        skipReminderIfSoon(appointment);
        Appointment saved = appointmentRepository.save(appointment);
        notifier.publish(NoticeKind.REQUESTED, saved);
        notifier.publish(NoticeKind.NEW_BOOKING, saved);
        return saved;
    }

    /** Lo que apunta el negocio cuando alguien pide cita por teléfono o en el local. */
    public record PhoneAppointment(String clientName, String clientPhone, Long serviceId, Long professionalId,
                                   LocalDate date, LocalTime startTime) {
    }

    // Queda confirmada: la ha puesto el propio negocio
    @Transactional
    public Appointment addByBusiness(Long businessId, PhoneAppointment data) {
        businessAccess.check(businessId);
        UserService.checkName(data.clientName());

        Business business = new Business();
        business.setId(businessId);
        OfferedService service = new OfferedService();
        service.setId(data.serviceId());

        Appointment appointment = new Appointment(
                data.date(), data.startTime(), null, AppointmentStatus.CONFIRMED, null, business, service);
        appointment.setGuest(data.clientName().strip(), UserService.cleanPhone(data.clientPhone()));
        if (data.professionalId() != null) {
            Professional professional = new Professional();
            professional.setId(data.professionalId());
            appointment.setProfessional(professional);
        }

        validateAppointment(appointment, null);
        if (!appointment.getBusiness().acceptsBookings(LocalDate.now())) {
            throw new IllegalArgumentException("Activa tu suscripción para añadir citas nuevas");
        }
        skipReminderIfSoon(appointment);
        return appointmentRepository.save(appointment);
    }

    public Optional<Appointment> getAppointmentById(Long id) {
        return Optional.of(findAllowed(id));
    }

    public List<Appointment> getAppointmentsByClientId(Long clientId) {
        if (!businessAccess.isAdmin() && !clientId.equals(businessAccess.currentUserId())) {
            throw new IllegalArgumentException("Cliente no encontrado");
        }
        return appointmentRepository.findByClientId(clientId);
    }

    public List<Appointment> getAppointmentsByBusinessId(Long businessId) {
        businessAccess.check(businessId);
        return appointmentRepository.findByBusinessId(businessId);
    }

    public List<Appointment> getAppointmentsByDate(LocalDate date) {
        if (businessAccess.isAdmin()) {
            return appointmentRepository.findByAppointmentDate(date);
        }
        return appointmentRepository.findVisibleByDate(date, businessAccess.currentUserId());
    }

    @Transactional
    public Appointment updateAppointment(Long id, Appointment updatedAppointment) {
        Appointment appointment = findAllowed(id);
        checkOpen(appointment);
        checkNotStarted(appointment);
        boolean canManage = businessAccess.canManage(appointment.getBusiness().getId());
        LocalDateTime previousStart = startOf(appointment);
        userRepository.lockById(businessAccess.currentUserId());
        checkNewService(appointment, updatedAppointment.getOfferedService());

        appointment.setAppointmentDate(updatedAppointment.getAppointmentDate());
        appointment.setStartTime(updatedAppointment.getStartTime());
        appointment.setOfferedService(updatedAppointment.getOfferedService());
        if (canManage) {
            if (updatedAppointment.getStatus() == AppointmentStatus.COMPLETED
                    || updatedAppointment.getStatus() == AppointmentStatus.NO_SHOW) {
                throw new IllegalArgumentException("La cita todavía no ha empezado");
            }
            appointment.setStatus(updatedAppointment.getStatus());
        } else {
            // Si la cambia el cliente, el negocio tiene que confirmarla otra vez
            appointment.setStatus(AppointmentStatus.PENDING);
        }

        validateAppointment(appointment, id);
        limitClient(appointment, false);
        return saveMoved(appointment, previousStart);
    }

    public void deleteAppointment(Long id) {
        Appointment appointment = findAllowed(id);
        businessAccess.check(appointment.getBusiness().getId());
        // Al cancelarla se avisa a la persona. Borrándola se presentaría sin saber nada
        if (isOpen(appointment) && startOf(appointment).isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Cancela la cita antes de borrarla: así avisamos al cliente");
        }
        appointmentRepository.delete(appointment);
    }

    // Get all appointments
    public List<Appointment> getAllAppointments() {
        return appointmentRepository.findAll();
    }


    @Transactional
    public Appointment cancelAppointment(Long id) {

        Appointment appointment = findAllowed(id);
        checkOpen(appointment);
        checkNotStarted(appointment);

        appointment.setStatus(AppointmentStatus.CANCELLED);
        notifier.publish(cancelledBy(isByBusiness(appointment)), appointment);
        if (isBySupport(appointment)) {
            notifier.publish(NoticeKind.CANCELLED_BY_SUPPORT, appointment);
        }

        return appointmentRepository.save(appointment);
    }

    // El negocio acepta una cita pendiente
    @Transactional
    public Appointment confirmAppointment(Long id) {
        Appointment appointment = findAllowed(id);
        businessAccess.check(appointment.getBusiness().getId());
        checkOpen(appointment);
        checkNotStarted(appointment);

        if (appointment.getStatus() == AppointmentStatus.PENDING) {
            appointment.setStatus(AppointmentStatus.CONFIRMED);
            notifier.publish(NoticeKind.CONFIRMED, appointment);
        }

        return appointmentRepository.save(appointment);
    }

    // El negocio marca como atendida una cita que ya ha empezado
    @Transactional
    public Appointment completeAppointment(Long id) {
        return close(id, AppointmentStatus.COMPLETED);
    }

    // La persona no se presentó. No se le envía nada
    @Transactional
    public Appointment markNoShow(Long id) {
        return close(id, AppointmentStatus.NO_SHOW);
    }

    // De atendida a no vino, y al revés, se puede cambiar: es fácil pulsar el botón que no era
    private Appointment close(Long id, AppointmentStatus result) {
        Appointment appointment = findAllowed(id);
        businessAccess.check(appointment.getBusiness().getId());

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException("No se puede modificar una cita cancelada");
        }
        if (startOf(appointment).isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("La cita todavía no ha empezado");
        }
        appointment.setStatus(result);

        return appointmentRepository.save(appointment);
    }

    // Horas de inicio en las que se puede reservar un servicio en una fecha.
    // Sin professionalId, basta con que quede libre alguno de los profesionales.
    // movingId es la cita que se quiere cambiar: su propio hueco cuenta como libre.
    @Transactional(readOnly = true)
    public List<LocalTime> getAvailableSlots(
            Long businessId, Long serviceId, LocalDate date, Long professionalId, Long movingId) {

        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
        businessAccess.checkVisible(business);

        OfferedService offeredService = offeredServiceRepository.findById(serviceId)
                .filter(service -> service.getBusiness().getId().equals(businessId))
                .orElseThrow(() -> new IllegalArgumentException("Servicio no encontrado"));

        Integer duration = offeredService.getDurationMinutes();
        if (duration == null || duration <= 0) {
            throw new IllegalArgumentException("La duración del servicio no es válida");
        }

        List<Professional> candidates = findCandidates(businessId, professionalId);

        // Fecha pasada, día cerrado o negocio que no acepta reservas: sin horas
        if (date.isBefore(LocalDate.now()) || business.getStatus() != BusinessStatus.APPROVED
                || closedPeriodRepository.isClosed(businessId, date)) {
            return List.of();
        }

        List<Appointment> dayAppointments = appointmentRepository
                .findByBusinessIdAndAppointmentDateAndStatusNot(
                        businessId, date, AppointmentStatus.CANCELLED).stream()
                .filter(appointment -> !appointment.getId().equals(movingId))
                .toList();

        boolean isToday = date.equals(LocalDate.now());
        LocalTime now = LocalTime.now();
        List<LocalTime> slots = new ArrayList<>();

        for (WorkingHours range : workingHoursRepository
                .findByBusinessIdAndDayOfWeekOrderByOpenTime(businessId, date.getDayOfWeek())) {

            // Se calcula en minutos para no pasar de medianoche
            int close = toMinutes(range.getCloseTime());

            for (int start = toMinutes(range.getOpenTime());
                 start + duration <= close;
                 start += SLOT_STEP_MINUTES) {

                LocalTime startTime = LocalTime.of(start / 60, start % 60);
                LocalTime endTime = startTime.plusMinutes(duration);

                List<Appointment> overlapping = dayAppointments.stream()
                        .filter(a -> a.getStartTime().isBefore(endTime) && a.getEndTime().isAfter(startTime))
                        .toList();

                boolean past = isToday && !startTime.isAfter(now);

                if (!past && candidates.stream().anyMatch(candidate -> isFree(candidate, overlapping))) {
                    slots.add(startTime);
                }
            }
        }

        return slots;
    }

    // Quién podría atender: el elegido o cualquiera del equipo.
    // Un negocio sin equipo se trata como un único profesional sin datos (null).
    private List<Professional> findCandidates(Long businessId, Long professionalId) {
        List<Professional> team = professionalRepository.findByBusinessIdAndActiveTrueOrderById(businessId);

        if (professionalId != null) {
            return team.stream()
                    .filter(professional -> professional.getId().equals(professionalId))
                    .findFirst()
                    .map(List::of)
                    .orElseThrow(() -> new IllegalArgumentException("Profesional no encontrado"));
        }
        return team.isEmpty() ? Collections.singletonList(null) : team;
    }

    // Una cita sin profesional asignado ocupa a todo el equipo
    private boolean isFree(Professional professional, List<Appointment> overlapping) {
        return overlapping.stream().allMatch(appointment ->
                professional != null
                        && appointment.getProfessional() != null
                        && !appointment.getProfessional().getId().equals(professional.getId()));
    }

    private int toMinutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    // Main appointment validations
    private void validateAppointment(
            Appointment appointment,
            Long appointmentId
    ) {

        if (appointment.getAppointmentDate() == null ||
                appointment.getStartTime() == null ||
                appointment.getBusiness() == null ||
                appointment.getBusiness().getId() == null ||
                appointment.getOfferedService() == null ||
                appointment.getOfferedService().getId() == null ||
                appointment.getStatus() == null) {

            throw new IllegalArgumentException("Faltan datos obligatorios de la cita");
        }

        if (appointment.getAppointmentDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("No puedes reservar en una fecha pasada");
        }

        if (appointment.getAppointmentDate().equals(LocalDate.now())
                && !appointment.getStartTime().isAfter(LocalTime.now())) {

            throw new IllegalArgumentException("La hora de la reserva debe ser futura");
        }

        if (appointment.getAppointmentDate().isAfter(LocalDate.now().plusYears(MAX_YEARS_AHEAD))) {
            throw new IllegalArgumentException("Esa fecha está demasiado lejos. Revisa el año");
        }

        User client = !appointment.hasAccount() ? null : userRepository.findById(appointment.getClient().getId())
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado"));

        Business business = businessRepository.findById(
                appointment.getBusiness().getId()
        ).orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));

        if (business.getStatus() != BusinessStatus.APPROVED) {
            throw new IllegalArgumentException("El negocio no está disponible para reservas");
        }

        OfferedService offeredService = offeredServiceRepository.findById(
                appointment.getOfferedService().getId()
        ).orElseThrow(() -> new IllegalArgumentException("Servicio no encontrado"));

        if (offeredService.getBusiness() == null ||
                !offeredService.getBusiness().getId().equals(business.getId())) {

            throw new IllegalArgumentException("El servicio no pertenece a este negocio");
        }

        // Las citas que ya existen sí se pueden mover
        if (appointmentId == null && !offeredService.isActive()) {
            throw new IllegalArgumentException("Este servicio ya no se ofrece");
        }

        if (offeredService.getDurationMinutes() == null || offeredService.getDurationMinutes() <= 0) {
            throw new IllegalArgumentException("La duración del servicio no es válida");
        }

        LocalTime endTime = appointment.getStartTime()
                .plusMinutes(offeredService.getDurationMinutes());

        if (!endTime.isAfter(appointment.getStartTime())) {
            throw new IllegalArgumentException("La duración de la cita no es válida");
        }

        appointment.setEndTime(endTime);

        validateBusinessWorkingHours(business.getId(), appointment);

        if (appointment.getStatus() != AppointmentStatus.CANCELLED) {
            assignProfessional(appointment, appointmentId);
            if (appointment.hasAccount()) {
                validateClientAvailability(appointment, appointmentId);
            }
        }

        appointment.setClient(client);
        appointment.setBusiness(business);
        appointment.setOfferedService(offeredService);
    }

    // Partially update appointment
    @Transactional
    public Appointment patchAppointment(Long id, AppointmentDTO dto) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        if (dto == null) {
            throw new IllegalArgumentException("Los datos de la cita son obligatorios");
        }

        Appointment appointment = findAllowed(id);
        checkOpen(appointment);
        checkNotStarted(appointment);
        LocalDateTime previousStart = startOf(appointment);
        boolean canManage = businessAccess.canManage(appointment.getBusiness().getId());
        userRepository.lockById(businessAccess.currentUserId());

        if (dto.getAppointmentDate() != null) {
            appointment.setAppointmentDate(dto.getAppointmentDate());
        }

        if (dto.getStartTime() != null) {
            appointment.setStartTime(dto.getStartTime());
        }

        // Si la mueve el cliente, el negocio tiene que confirmarla otra vez
        if (!canManage) {
            appointment.setStatus(AppointmentStatus.PENDING);
        }

        validateAppointment(appointment, id);
        limitClient(appointment, false);

        return saveMoved(appointment, previousStart);
    }

    // Guarda una cita cambiada y avisa a la otra parte si es a otra hora o se ha cancelado
    private Appointment saveMoved(Appointment appointment, LocalDateTime previousStart) {
        boolean byBusiness = isByBusiness(appointment);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            notifier.publish(cancelledBy(byBusiness), appointment);
            if (isBySupport(appointment)) {
                notifier.publish(NoticeKind.CANCELLED_BY_SUPPORT, appointment);
            }
        } else if (!startOf(appointment).equals(previousStart)) {
            skipReminderIfSoon(appointment);
            notifier.publish(byBusiness ? NoticeKind.MOVED_BY_BUSINESS : NoticeKind.MOVED_BY_CLIENT, appointment);
            if (isBySupport(appointment)) {
                notifier.publish(NoticeKind.MOVED_BY_SUPPORT, appointment);
            }
        }
        return appointmentRepository.save(appointment);
    }

    // Quien no es el cliente de la cita actúa en nombre del negocio
    private boolean isByBusiness(Appointment appointment) {
        return !appointment.isOf(businessAccess.currentUserId());
    }

    // Límites de quien reserva como cliente. El negocio y el administrador no los tienen
    private void limitClient(Appointment appointment, boolean isNew) {
        Long businessId = appointment.getBusiness().getId();
        if (businessAccess.canManage(businessId)) {
            return;
        }
        if (appointment.getAppointmentDate().isAfter(LocalDate.now().plusMonths(MAX_MONTHS_AHEAD))) {
            throw new IllegalArgumentException("Solo se puede reservar con 6 meses de antelación como máximo");
        }
        if (isNew && appointmentRepository.countByClientIdAndBusinessIdAndStatusInAndAppointmentDateGreaterThanEqual(
                appointment.getClient().getId(), businessId,
                List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED), LocalDate.now()) >= MAX_OPEN_PER_CLIENT) {
            throw new IllegalArgumentException(
                    "Ya tienes 5 citas pendientes en este negocio. Cuando pase alguna podrás pedir otra");
        }
        loginAttemptService.registerBooking(businessAccess.currentUserId());
    }

    // El administrador, en una cita que no es suya ni de su negocio: hay que avisar también al dueño
    private boolean isBySupport(Appointment appointment) {
        Long userId = businessAccess.currentUserId();
        return businessAccess.isAdmin()
                && !appointment.isOf(userId)
                && !appointment.getBusiness().getOwner().getId().equals(userId);
    }

    private NoticeKind cancelledBy(boolean byBusiness) {
        return byBusiness ? NoticeKind.CANCELLED_BY_BUSINESS : NoticeKind.CANCELLED_BY_CLIENT;
    }

    // Con menos de un día, el correo de la reserva ya hace de recordatorio. Sin cuenta, no hay correo
    private void skipReminderIfSoon(Appointment appointment) {
        appointment.setReminderSent(!appointment.hasAccount() || !startOf(appointment).isAfter(LocalDateTime.now().plusDays(1)));
    }

    private LocalDateTime startOf(Appointment appointment) {
        return appointment.getAppointmentDate().atTime(appointment.getStartTime());
    }

    // Check business working hours
    private void validateBusinessWorkingHours(
            Long businessId,
            Appointment appointment
    ) {

        if (closedPeriodRepository.isClosed(businessId, appointment.getAppointmentDate())) {
            throw new IllegalArgumentException("El negocio está cerrado ese día");
        }

        List<WorkingHours> ranges = workingHoursRepository
                .findByBusinessIdAndDayOfWeekOrderByOpenTime(
                        businessId,
                        appointment.getAppointmentDate().getDayOfWeek()
                );

        if (ranges.isEmpty()) {
            throw new IllegalArgumentException("El negocio no tiene horario configurado para ese día");
        }

        // La cita tiene que caber entera en un tramo: no puede cruzar el descanso
        List<WorkingHours> fitting = ranges.stream().filter(range ->
                !appointment.getStartTime().isBefore(range.getOpenTime())
                        && !appointment.getEndTime().isAfter(range.getCloseTime())).toList();

        if (fitting.isEmpty()) {
            throw new IllegalArgumentException("La reserva está fuera del horario del negocio");
        }

        // Un cliente solo puede empezar a las horas que se ofrecen. A las 10:07 dejaría huecos inservibles
        LocalTime start = appointment.getStartTime();
        if (!businessAccess.canManage(businessId) && fitting.stream().noneMatch(range -> isOffered(start, range))) {
            throw new IllegalArgumentException("Elige una de las horas que ofrece el negocio");
        }
    }

    private boolean isOffered(LocalTime start, WorkingHours range) {
        return start.getSecond() == 0 && start.getNano() == 0
                && (toMinutes(start) - toMinutes(range.getOpenTime())) % SLOT_STEP_MINUTES == 0;
    }

    // Comprueba que hay alguien libre y le asigna la cita.
    // Si la cita ya tiene profesional, o el cliente lo ha elegido, solo vale ese.
    private void assignProfessional(Appointment appointment, Long appointmentId) {

        Long businessId = appointment.getBusiness().getId();
        Long requestedId = appointment.getProfessional() == null
                ? null
                : appointment.getProfessional().getId();

        List<Professional> candidates = findCandidates(businessId, requestedId);

        List<Appointment> overlapping = appointmentRepository.findOverlapping(
                        businessId,
                        appointment.getAppointmentDate(),
                        AppointmentStatus.CANCELLED,
                        appointment.getStartTime(),
                        appointment.getEndTime()).stream()
                .filter(other -> !other.getId().equals(appointmentId))
                .toList();

        for (Professional candidate : candidates) {
            if (isFree(candidate, overlapping)) {
                appointment.setProfessional(candidate);
                return;
            }
        }

        throw new IllegalArgumentException("Esa hora ya está ocupada");
    }

    // Check client availability
    private void validateClientAvailability(
            Appointment appointment,
            Long appointmentId
    ) {

        boolean unavailable;

        if (appointmentId == null) {

            unavailable = appointmentRepository.clientBusy(
                    appointment.getClient().getId(),
                    appointment.getAppointmentDate(),
                    AppointmentStatus.CANCELLED,
                    appointment.getStartTime(),
                    appointment.getEndTime()
            );

        } else {

            unavailable = appointmentRepository.clientBusyOnUpdate(
                    appointment.getClient().getId(),
                    appointmentId,
                    appointment.getAppointmentDate(),
                    AppointmentStatus.CANCELLED,
                    appointment.getStartTime(),
                    appointment.getEndTime()
            );
        }

        if (unavailable) {
            throw new IllegalArgumentException(
                    "El cliente ya tiene una cita en ese horario"
            );
        }
    }

    // Al cambiar de servicio, el nuevo tiene que seguir ofreciéndose. El que ya tenía la cita puede haberse retirado
    private void checkNewService(Appointment appointment, OfferedService requested) {
        if (requested == null || requested.getId() == null
                || requested.getId().equals(appointment.getOfferedService().getId())) {
            return;
        }
        if (offeredServiceRepository.findById(requested.getId()).filter(OfferedService::isActive).isEmpty()) {
            throw new IllegalArgumentException("Este servicio ya no se ofrece");
        }
    }

    private boolean isOpen(Appointment appointment) {
        return appointment.getStatus() == AppointmentStatus.PENDING
                || appointment.getStatus() == AppointmentStatus.CONFIRMED;
    }

    // Una cita que ya ha empezado se marca como atendida o no presentada. Ni se cancela ni se cambia
    private void checkNotStarted(Appointment appointment) {
        if (!startOf(appointment).isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Esta cita ya ha empezado o ha pasado");
        }
    }

    // Una cita cerrada ya no se puede cambiar
    private void checkOpen(Appointment appointment) {
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException("No se puede modificar una cita cancelada");
        }
        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new IllegalArgumentException("No se puede modificar una cita completada");
        }
        if (appointment.getStatus() == AppointmentStatus.NO_SHOW) {
            throw new IllegalArgumentException("No se puede modificar una cita a la que no vino nadie");
        }
    }

    private Appointment findAllowed(Long id) {
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Cita no encontrada"));

        boolean isMine = appointment.isOf(businessAccess.currentUserId());

        if (!isMine && !businessAccess.canManage(appointment.getBusiness().getId())) {
            throw new IllegalArgumentException("Cita no encontrada");
        }
        return appointment;
    }
}
