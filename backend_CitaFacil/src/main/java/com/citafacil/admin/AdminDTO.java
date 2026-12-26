package com.citafacil.admin;

import com.citafacil.dto.appointmentDTO.AppointmentResponseDTO;
import com.citafacil.dto.businessDTO.AdminBusinessResponseDTO;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Lo que recibe y envía la administración. Nunca lleva contraseñas ni claves. */
public final class AdminDTO {

    private AdminDTO() {
    }

    public record Summary(long clients, long owners, long appointmentsToday, long appointmentsNextWeek,
                          long pendingMessages) {
    }

    public record UserRow(Long id, String name, String email, String phone, Role role,
                          boolean emailVerified, boolean blocked, boolean twoFactor) {

        static UserRow from(User user) {
            return new UserRow(user.getId(), user.getName(), user.getEmail(), user.getPhone(), user.getRole(),
                    user.isEmailVerified(), user.isBlocked(), user.getTotpSecret() != null);
        }
    }

    public record UserDetail(UserRow user, List<AdminBusinessResponseDTO> businesses,
                             List<AppointmentResponseDTO> appointments) {
    }

    public record ActionRow(Long id, String admin, String action, AdminTarget targetType, Long targetId,
                            String target, String detail, Instant at) {
    }

    public record ProfileRequest(String name, String phone) {
    }

    public record EmailRequest(String email) {
    }

    public record BlockRequest(boolean blocked, String reason) {
    }

    public record FreeUntilRequest(LocalDate date) {
    }
}
