package com.citafacil.controller;

import com.citafacil.dto.two_factorDTO.TwoFactorRequestDTO;
import com.citafacil.dto.two_factorDTO.TwoFactorSetupDTO;
import com.citafacil.security.TwoFactorService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Código de verificación del móvil del administrador conectado.
 * Todas las rutas /api/admin/** exigen el rol ADMIN en SecurityConfig.
 */
@RestController
@RequestMapping("/api/admin/two-factor")
public class TwoFactorController {

    private final TwoFactorService twoFactorService;

    public TwoFactorController(TwoFactorService twoFactorService) {
        this.twoFactorService = twoFactorService;
    }

    @GetMapping
    public Map<String, Boolean> getStatus() {
        return Map.of("enabled", twoFactorService.isEnabled());
    }

    @PostMapping("/setup")
    public TwoFactorSetupDTO setup(@RequestBody TwoFactorRequestDTO request) {
        return twoFactorService.setup(request.password());
    }

    @PostMapping("/enable")
    public void enable(@RequestBody TwoFactorRequestDTO request) {
        twoFactorService.enable(request.code());
    }

    @PostMapping("/disable")
    public void disable(@RequestBody TwoFactorRequestDTO request) {
        twoFactorService.disable(request.password(), request.code());
    }
}
