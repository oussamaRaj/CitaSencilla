package com.citafacil.controller;

import com.citafacil.dto.offered_serviceDTO.OfferedServicePatchDTO;
import com.citafacil.dto.offered_serviceDTO.OfferedServiceResponseDTO;
import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.service.OfferedServiceService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * Controlador encargado de gestionar los servicios ofrecidos.
 *
 * @author Ussama
 * @version 1.0.0
 */

@RestController
@RequestMapping("/api/offered-services")
public class OfferedServiceController {

    private final OfferedServiceService offeredServiceService;

    public OfferedServiceController(OfferedServiceService offeredServiceService) {
        this.offeredServiceService = offeredServiceService;
    }

    /**
     * Obtiene todos los servicios.
     */
    @GetMapping
    public List<OfferedServiceResponseDTO> getAllOfferedServices() {
        return offeredServiceService.getAllOfferedServices().stream()
                .map(OfferedServiceResponseDTO::from)
                .toList();
    }

    /**
     * Busca un servicio por su ID.
     */
    @GetMapping("/{id}")
    public Optional<OfferedServiceResponseDTO> getOfferedServiceById(
            @PathVariable Long id) {
        return offeredServiceService.getOfferedServiceById(id)
                .map(OfferedServiceResponseDTO::from);
    }

    /**
     * Obtiene los servicios de un negocio.
     */
    @GetMapping("/business/{businessId}")
    public List<OfferedServiceResponseDTO> getOfferedServicesByBusinessId(
            @PathVariable Long businessId) {
        return offeredServiceService.getOfferedServicesByBusinessId(businessId).stream()
                .map(OfferedServiceResponseDTO::from)
                .toList();
    }

    /**
     * Crea un nuevo servicio.
     */
    @PostMapping
    public OfferedServiceResponseDTO createOfferedService(
            @RequestBody OfferedService offeredService) {
        return OfferedServiceResponseDTO.from(offeredServiceService.saveOfferedService(offeredService));
    }

    /**
     * Actualiza un servicio existente.
     */
    @PutMapping("/{id}")
    public OfferedServiceResponseDTO updateOfferedService(
            @PathVariable Long id,
            @RequestBody OfferedService offeredService) {
        return OfferedServiceResponseDTO.from(offeredServiceService.updateOfferedService(id, offeredService));
    }

    /**
     * Actualiza parcialmente los datos de un servicio.
     *
     * @param id       Identificador del negocio.
     * @param offeredServiceDTO Datos que se quieren modificar.
     * @return Servicio actualizado.
     */
    @PatchMapping("/{id}")
    public OfferedServiceResponseDTO patchOfferedService(@PathVariable Long id,
                                              @RequestBody OfferedServicePatchDTO offeredServiceDTO) {
        return OfferedServiceResponseDTO.from(offeredServiceService.patchOfferedService(id, offeredServiceDTO));
    }

    /**
     * Elimina un servicio.
     */
    @DeleteMapping("/{id}")
    public void deleteOfferedService(@PathVariable Long id) {
        offeredServiceService.deleteOfferedService(id);
    }
}
