package com.citafacil.controller;

import com.citafacil.dto.professionalDTO.ProfessionalRequestDTO;
import com.citafacil.dto.professionalDTO.ProfessionalResponseDTO;
import com.citafacil.service.ProfessionalService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Profesionales de un negocio.
 */
@RestController
@RequestMapping("/api/professionals")
public class ProfessionalController {

    private final ProfessionalService professionalService;

    public ProfessionalController(ProfessionalService professionalService) {
        this.professionalService = professionalService;
    }

    @GetMapping("/business/{businessId}")
    public List<ProfessionalResponseDTO> getProfessionals(@PathVariable Long businessId) {
        return professionalService.getProfessionals(businessId).stream()
                .map(ProfessionalResponseDTO::from)
                .toList();
    }

    @PostMapping
    public ProfessionalResponseDTO createProfessional(@RequestBody ProfessionalRequestDTO request) {
        return ProfessionalResponseDTO.from(
                professionalService.createProfessional(request.businessId(), request.name()));
    }

    @PatchMapping("/{id}")
    public ProfessionalResponseDTO renameProfessional(
            @PathVariable Long id,
            @RequestBody ProfessionalRequestDTO request) {
        return ProfessionalResponseDTO.from(professionalService.renameProfessional(id, request.name()));
    }

    // No se borra: deja de aparecer y conserva sus citas pasadas
    @DeleteMapping("/{id}")
    public void deactivateProfessional(@PathVariable Long id) {
        professionalService.deactivateProfessional(id);
    }
}
