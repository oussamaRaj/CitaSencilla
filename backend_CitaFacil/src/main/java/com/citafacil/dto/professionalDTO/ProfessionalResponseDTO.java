package com.citafacil.dto.professionalDTO;

import com.citafacil.entity.professional.Professional;

/**
 * Datos públicos de un profesional.
 */
public record ProfessionalResponseDTO(Long id, String name, Long businessId) {

    public static ProfessionalResponseDTO from(Professional professional) {
        return new ProfessionalResponseDTO(
                professional.getId(),
                professional.getName(),
                professional.getBusiness().getId()
        );
    }
}
