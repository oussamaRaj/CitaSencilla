package com.citafacil.admin;

import com.citafacil.admin.AdminDTO.*;
import com.citafacil.dto.businessDTO.AdminBusinessResponseDTO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Herramientas del administrador para resolver problemas.
 * Todas las rutas /api/admin/** exigen el rol ADMIN en SecurityConfig.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/summary")
    public Summary summary() {
        return adminService.summary();
    }

    // Por nombre, correo o teléfono. Sin texto, los últimos registrados
    @GetMapping("/users")
    public List<UserRow> findUsers(@RequestParam(defaultValue = "") String search) {
        return adminService.findUsers(search);
    }

    @GetMapping("/users/{id}")
    public UserDetail getUser(@PathVariable Long id) {
        return adminService.getUser(id);
    }

    @PutMapping("/users/{id}")
    public UserRow updateProfile(@PathVariable Long id, @RequestBody ProfileRequest request) {
        return adminService.updateProfile(id, request.name(), request.phone());
    }

    @PatchMapping("/users/{id}/email")
    public UserRow changeEmail(@PathVariable Long id, @RequestBody EmailRequest request) {
        return adminService.changeEmail(id, request.email());
    }

    // Da el correo por bueno cuando no le llega el código
    @PostMapping("/users/{id}/verify-email")
    public UserRow verifyEmail(@PathVariable Long id) {
        return adminService.verifyEmail(id);
    }

    // Quita la espera por demasiados intentos y le envía un código para poner otra contraseña
    @PostMapping("/users/{id}/password-reset")
    public void sendPasswordReset(@PathVariable Long id, HttpServletRequest request) {
        adminService.sendPasswordReset(id, request.getRemoteAddr());
    }

    // El motivo solo hace falta para bloquear
    @PatchMapping("/users/{id}/blocked")
    public UserRow setBlocked(
            @PathVariable Long id, @RequestBody BlockRequest request, HttpServletRequest httpRequest) {
        httpRequest.setAttribute(AdminActionInterceptor.DETAIL, request.blocked() ? request.reason() : null);
        return adminService.setBlocked(id, request.blocked(), request.reason());
    }

    @PostMapping("/users/{id}/erase")
    public void erase(@PathVariable Long id) {
        adminService.erase(id);
    }

    // Alarga el tiempo gratis de un negocio hasta ese día, incluido
    @PatchMapping("/businesses/{id}/free-until")
    public AdminBusinessResponseDTO setFreeUntil(
            @PathVariable Long id, @RequestBody FreeUntilRequest request, HttpServletRequest httpRequest) {
        AdminBusinessResponseDTO business = adminService.setFreeUntil(id, request.date());
        httpRequest.setAttribute(AdminActionInterceptor.DETAIL, request.date().toString());
        return business;
    }

    // Pasa el negocio a otra persona, que ya tiene que tener cuenta
    @PatchMapping("/businesses/{id}/owner")
    public AdminBusinessResponseDTO changeOwner(@PathVariable Long id, @RequestBody EmailRequest request) {
        return adminService.changeOwner(id, request.email());
    }

    @GetMapping("/actions")
    public List<ActionRow> actions() {
        return adminService.actions();
    }
}
