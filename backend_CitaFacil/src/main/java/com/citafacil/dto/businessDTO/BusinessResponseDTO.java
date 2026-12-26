package com.citafacil.dto.businessDTO;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.business.BusinessType;

import java.time.LocalDate;

/**
 * Datos públicos de un negocio. No incluye a su propietario.
 * statusReason solo tiene valor si está rechazado o suspendido, y así solo lo ven su dueño y el administrador.
 */
public record BusinessResponseDTO(
        Long id,
        String name,
        BusinessType type,
        BusinessStatus status,
        String statusReason,
        String description,
        String address,
        String phone,
        boolean acceptsBookings
) {

    public static BusinessResponseDTO from(Business business) {
        return new BusinessResponseDTO(
                business.getId(),
                business.getName(),
                business.getType(),
                business.getStatus(),
                business.getStatusReason(),
                business.getDescription(),
                business.getAddress(),
                business.getPhone(),
                business.acceptsBookings(LocalDate.now())
        );
    }
}
