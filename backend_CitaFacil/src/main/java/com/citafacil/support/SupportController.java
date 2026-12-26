package com.citafacil.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Mensajes desde la página de Contacto y desde el chat de ayuda. Se puede escribir sin haber iniciado sesión. */
@RestController
@RequestMapping("/api/support")
public class SupportController {

    /**
     * name y email solo se usan sin sesión: con ella, se responde al correo de la cuenta.
     * report: avisa de un contenido ilegal o falso, y page dice cuál.
     */
    public record SupportRequest(String name, String email, String topic, String message, String page, Boolean report) {
    }

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @PostMapping
    public void send(@RequestBody SupportRequest request, Authentication authentication, HttpServletRequest httpRequest) {
        Long userId = authentication == null ? null : Long.valueOf(authentication.getName());
        supportService.send(userId, request, httpRequest.getRemoteAddr());
    }
}
