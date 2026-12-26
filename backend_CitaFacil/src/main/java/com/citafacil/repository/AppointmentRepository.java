
package com.citafacil.repository;

import java.util.Collection;
import com.citafacil.entity.appointment.Appointment;
import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.professional.Professional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    // Con la persona, el negocio, el servicio y el profesional en la misma consulta
    @EntityGraph(attributePaths = {"client", "business", "offeredService", "professional"})
    List<Appointment> findByClientId(Long clientId);

    @EntityGraph(attributePaths = {"client", "business", "offeredService", "professional"})
    List<Appointment> findByBusinessId(Long businessId);

    @EntityGraph(attributePaths = {"client", "business", "offeredService", "professional"})
    List<Appointment> findByAppointmentDate(LocalDate appointmentDate);

    long countByClientIdAndBusinessIdAndStatusInAndAppointmentDateGreaterThanEqual(
            Long clientId, Long businessId, Collection<AppointmentStatus> statuses, LocalDate from);

    boolean existsByOfferedServiceId(Long offeredServiceId);

    long countByAppointmentDateBetweenAndStatusNot(LocalDate from, LocalDate to, AppointmentStatus status);

    // Citas que ocupan hueco en un día: todas menos las del estado indicado
    List<Appointment> findByBusinessIdAndAppointmentDateAndStatusNot(
            Long businessId,
            LocalDate appointmentDate,
            AppointmentStatus status
    );

    List<Appointment> findByClientIdAndAppointmentDate(
            Long clientId,
            LocalDate appointmentDate
    );

    // Citas de un negocio que se solapan con un horario
    @Query("""
        SELECT a FROM Appointment a
        WHERE a.business.id = :businessId
        AND a.appointmentDate = :date
        AND a.status <> :status
        AND a.startTime < :endTime
        AND a.endTime > :startTime
    """)
    List<Appointment> findOverlapping(
            @Param("businessId") Long businessId,
            @Param("date") LocalDate date,
            @Param("status") AppointmentStatus status,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime
    );

    // Citas sin recordar que empiezan en las próximas 24 horas
    @Query("""
        SELECT a FROM Appointment a
        WHERE a.reminderSent = false
        AND a.status IN (:pending, :confirmed)
        AND ((a.appointmentDate = :today AND a.startTime > :now)
            OR (a.appointmentDate = :tomorrow AND a.startTime <= :now))
    """)
    List<Appointment> findToRemind(
            @Param("today") LocalDate today,
            @Param("tomorrow") LocalDate tomorrow,
            @Param("now") LocalTime now,
            @Param("pending") AppointmentStatus pending,
            @Param("confirmed") AppointmentStatus confirmed
    );

    // Devuelve 0 si ya estaba marcada
    @Modifying
    @Query("UPDATE Appointment a SET a.reminderSent = true WHERE a.id = :id AND a.reminderSent = false")
    int markReminded(@Param("id") Long id);

    // Pasa a un profesional las citas del negocio que no tienen ninguno
    @Modifying
    @Query("""
        UPDATE Appointment a SET a.professional = :professional
        WHERE a.business.id = :businessId
        AND a.professional IS NULL
    """)
    int assignProfessional(
            @Param("businessId") Long businessId,
            @Param("professional") Professional professional
    );

    @Query("""
        SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
        FROM Appointment a
        WHERE a.professional.id = :professionalId
        AND a.status <> :status
        AND (a.appointmentDate > :today
            OR (a.appointmentDate = :today AND a.endTime > :now))
    """)
    boolean hasUpcoming(
            @Param("professionalId") Long professionalId,
            @Param("status") AppointmentStatus status,
            @Param("today") LocalDate today,
            @Param("now") LocalTime now
    );

    @Query("""
        SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
        FROM Appointment a
        WHERE a.client.id = :clientId
        AND a.appointmentDate = :date
        AND a.status <> :status
        AND a.startTime < :endTime
        AND a.endTime > :startTime
    """)
    boolean clientBusy(
            @Param("clientId") Long clientId,
            @Param("date") LocalDate date,
            @Param("status") AppointmentStatus status,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime
    );

    @Query("""
        SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
        FROM Appointment a
        WHERE a.client.id = :clientId
        AND a.id <> :appointmentId
        AND a.appointmentDate = :date
        AND a.status <> :status
        AND a.startTime < :endTime
        AND a.endTime > :startTime
    """)
    boolean clientBusyOnUpdate(
            @Param("clientId") Long clientId,
            @Param("appointmentId") Long appointmentId,
            @Param("date") LocalDate date,
            @Param("status") AppointmentStatus status,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime
    );

    @EntityGraph(attributePaths = {"client", "business", "offeredService", "professional"})
    @Query("""
    SELECT a FROM Appointment a
    WHERE a.appointmentDate = :date
    AND (a.client.id = :userId OR a.business.owner.id = :userId)
""")
    List<Appointment> findVisibleByDate(@Param("date") LocalDate date,
                                        @Param("userId") Long userId);
}
