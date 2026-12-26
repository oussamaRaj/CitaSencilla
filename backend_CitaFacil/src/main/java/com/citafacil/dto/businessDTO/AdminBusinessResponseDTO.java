package com.citafacil.dto.businessDTO;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.business.BusinessType;

/**
 * Datos de un negocio para el administrador. Incluye el contacto del propietario y la suscripción.
 */
public record AdminBusinessResponseDTO(
        Long id,
        String name,
        BusinessType type,
        BusinessStatus status,
        String statusReason,
        String description,
        String address,
        String phone,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        SubscriptionResponseDTO subscription
) {

    public static AdminBusinessResponseDTO from(Business business) {
        return new AdminBusinessResponseDTO(
                business.getId(),
                business.getName(),
                business.getType(),
                business.getStatus(),
                business.getStatusReason(),
                business.getDescription(),
                business.getAddress(),
                business.getPhone(),
                business.getOwner().getId(),
                business.getOwner().getName(),
                business.getOwner().getEmail(),
                SubscriptionResponseDTO.from(business)
        );
    }
}
