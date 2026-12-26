package com.citafacil.controller;

import com.citafacil.dto.login_request.LoginRequestDTO;
import com.citafacil.dto.accountDTO.EmailRequestDTO;
import com.citafacil.dto.accountDTO.PasswordResetDTO;
import com.citafacil.security.AuthService;
import com.citafacil.service.AccountService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AccountService accountService;

    public AuthController(AuthService authService, AccountService accountService) {
        this.authService = authService;
        this.accountService = accountService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(
            @RequestBody LoginRequestDTO request,
            HttpServletRequest httpRequest) {

        String token = authService.login(
                request.getEmail(),
                request.getPassword(),
                request.getEmailCode(),
                request.getCode(),
                httpRequest.getRemoteAddr()
        );

        return ResponseEntity.ok(Map.of("token", token));
    }

    // Envía otro código para confirmar el correo
    @PostMapping("/verification")
    public void resendVerification(@RequestBody EmailRequestDTO request, HttpServletRequest httpRequest) {
        accountService.resendVerification(request.email(), request.password(), httpRequest.getRemoteAddr());
    }

    // Contraseña olvidada: envía un código. Responde igual exista o no la cuenta
    @PostMapping("/password/forgot")
    public void forgotPassword(@RequestBody EmailRequestDTO request, HttpServletRequest httpRequest) {
        accountService.requestPasswordReset(request.email(), httpRequest.getRemoteAddr());
    }

    @PostMapping("/password/reset")
    public void resetPassword(@RequestBody PasswordResetDTO request, HttpServletRequest httpRequest) {
        accountService.resetPassword(
                request.email(), request.code(), request.newPassword(), httpRequest.getRemoteAddr());
    }
}
