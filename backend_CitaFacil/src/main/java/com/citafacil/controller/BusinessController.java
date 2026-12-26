
package com.citafacil.controller;

import com.citafacil.dto.businessDTO.BusinessPatchDTO;
import com.citafacil.dto.businessDTO.BusinessResponseDTO;
import com.citafacil.dto.businessDTO.SubscriptionResponseDTO;
import com.citafacil.entity.business.Business;
import com.citafacil.service.BusinessService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * @author Ussama
 * @version 1.0.0
 * Controlador encargado de gestionar las peticiones de negocios.
 */
@RestController
@RequestMapping("/api/businesses")
public class BusinessController {

    private final BusinessService businessService;

    public BusinessController(BusinessService businessService) {
        this.businessService = businessService;
    }

    /**
     * Obtiene todos los negocios.
     *
     * @return Lista de negocios.
     */
    @GetMapping
    public List<BusinessResponseDTO> getAllBusinesses() {
        return businessService.getAllBusinesses().stream()
                .map(BusinessResponseDTO::from)
                .toList();
    }

    /**
     * Obtiene los negocios del usuario autenticado, con su estado.
     *
     * @return Lista de negocios propios.
     */
    @GetMapping("/mine")
    public List<BusinessResponseDTO> getMyBusinesses() {
        return businessService.getMyBusinesses().stream()
                .map(BusinessResponseDTO::from)
                .toList();
    }

    /**
     * Busca un negocio por su ID.
     *
     * @param id Identificador del negocio.
     * @return Negocio encontrado, si existe.
     */
    @GetMapping("/{id}")
    public Optional<BusinessResponseDTO> getBusinessById(@PathVariable Long id) {
        return businessService.getBusinessById(id)
                .map(BusinessResponseDTO::from);
    }

    /**
     * Estado de la suscripción. Solo para el dueño del negocio y el administrador.
     *
     * @param id Identificador del negocio.
     * @return Mes gratis, pagada o caducada, y hasta qué día.
     */
    @GetMapping("/{id}/subscription")
    public SubscriptionResponseDTO getSubscription(@PathVariable Long id) {
        return SubscriptionResponseDTO.from(businessService.getBusinessWithSubscription(id));
    }

    /**
     * Crea un nuevo negocio.
     *
     * @param business Datos del negocio recibidos en formato JSON.
     * @return Negocio creado.
     */
    @PostMapping
    public BusinessResponseDTO createBusiness(@RequestBody Business business) {
        return BusinessResponseDTO.from(businessService.saveBusiness(business));
    }

    /**
     * Actualiza los datos de un negocio existente.
     *
     * @param id       Identificador del negocio.
     * @param business Nuevos datos del negocio.
     * @return Negocio actualizado.
     */
    @PutMapping("/{id}")
    public BusinessResponseDTO updateBusiness(
            @PathVariable Long id,
            @RequestBody Business business) {

        return BusinessResponseDTO.from(businessService.updateBusiness(id, business));
    }

    /**
     * Actualiza parcialmente los datos de un negocio.
     *
     * @param id       Identificador del negocio.
     * @param businessDto Datos que se quieren modificar.
     * @return Negocio actualizado.
     */
    @PatchMapping("/{id}")
    public BusinessResponseDTO patchBusiness(
            @PathVariable Long id,
            @RequestBody BusinessPatchDTO businessDto) {

        return BusinessResponseDTO.from(businessService.patchBusiness(id, businessDto));
    }

    /**
     * Elimina un negocio por su ID.
     *
     * @param id Identificador del negocio.
     */
    @DeleteMapping("/{id}")
    public void deleteBusiness(@PathVariable Long id) {
        businessService.deleteBusiness(id);
    }
}