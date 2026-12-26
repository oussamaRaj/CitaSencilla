package com.citafacil.controller;

import com.citafacil.dto.businessDTO.AdminBusinessResponseDTO;
import com.citafacil.admin.AdminActionInterceptor;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.service.BusinessService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Revisión de negocios por el administrador.
 * Todas las rutas /api/admin/** exigen el rol ADMIN en SecurityConfig.
 */
@RestController
@RequestMapping("/api/admin/businesses")
public class AdminBusinessController {

    /** Lo que se le explica al dueño, por correo y en la web. */
    public record ReasonRequest(String reason) {
    }

    private final BusinessService businessService;

    public AdminBusinessController(BusinessService businessService) {
        this.businessService = businessService;
    }

    // Por ejemplo: /api/admin/businesses?status=PENDING
    @GetMapping
    public List<AdminBusinessResponseDTO> getBusinesses(
            @RequestParam(required = false) BusinessStatus status) {
        return businessService.getBusinessesForAdmin(status).stream()
                .map(AdminBusinessResponseDTO::from)
                .toList();
    }

    // Aprueba una solicitud o reactiva un negocio suspendido
    @PatchMapping("/{id}/approve")
    public AdminBusinessResponseDTO approve(@PathVariable Long id) {
        return AdminBusinessResponseDTO.from(businessService.approveBusiness(id));
    }

    @PatchMapping("/{id}/reject")
    public AdminBusinessResponseDTO reject(
            @PathVariable Long id, @RequestBody ReasonRequest request, HttpServletRequest httpRequest) {
        httpRequest.setAttribute(AdminActionInterceptor.DETAIL, request.reason());
        return AdminBusinessResponseDTO.from(businessService.rejectBusiness(id, request.reason()));
    }

    @PatchMapping("/{id}/suspend")
    public AdminBusinessResponseDTO suspend(
            @PathVariable Long id, @RequestBody ReasonRequest request, HttpServletRequest httpRequest) {
        httpRequest.setAttribute(AdminActionInterceptor.DETAIL, request.reason());
        return AdminBusinessResponseDTO.from(businessService.suspendBusiness(id, request.reason()));
    }
}
