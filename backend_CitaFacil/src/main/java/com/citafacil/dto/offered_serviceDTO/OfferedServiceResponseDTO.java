package com.citafacil.dto.offered_serviceDTO;

import com.citafacil.entity.offered_service.OfferedService;

import java.math.BigDecimal;

/**
 * Datos públicos de un servicio.
 */
public record OfferedServiceResponseDTO(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer durationMinutes,
        Long businessId
) {

    public static OfferedServiceResponseDTO from(OfferedService service) {
        return new OfferedServiceResponseDTO(
                service.getId(),
                service.getName(),
                service.getDescription(),
                service.getPrice(),
                service.getDurationMinutes(),
                service.getBusiness().getId()
        );
    }
}
