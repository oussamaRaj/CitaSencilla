package com.citafacil.controller;

import java.util.Map;
import com.citafacil.dto.accountDTO.AccountDeleteDTO;
import com.citafacil.dto.accountDTO.EmailChangeDTO;
import com.citafacil.dto.UserDTO.PasswordUpdateDTO;
import com.citafacil.dto.UserDTO.UserCreateDTO;
import com.citafacil.dto.UserDTO.UserResponseDTO;
import com.citafacil.dto.UserDTO.UserUpdateDTO;
import com.citafacil.service.AccountService;
import com.citafacil.service.UserService;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AccountService accountService;

    public UserController(UserService userService, AccountService accountService) {
        this.userService = userService;
        this.accountService = accountService;
    }

    // GET: Obtener todos los usuarios
    @GetMapping
    public List<UserResponseDTO> getAllUsers() {
        return userService.getAllUsers();
    }

    // GET: Obtener un usuario por ID
    @PreAuthorize("hasRole('ADMIN') or #id.toString() == authentication.name")
    @GetMapping("/{id}")
    public ResponseEntity<UserResponseDTO> getUserById(@PathVariable Long id) {

        return userService.getUserById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // POST: Registrar un usuario
    @PostMapping
    public UserResponseDTO createUser(@RequestBody UserCreateDTO dto, HttpServletRequest request) {
        return accountService.register(dto, request.getRemoteAddr());
    }

    // PUT: Actualizar el perfil de un usuario
    @PreAuthorize("hasRole('ADMIN') or #id.toString() == authentication.name")
    @PutMapping("/{id}")
    public UserResponseDTO updateUser(
            @PathVariable Long id,
            @RequestBody UserUpdateDTO dto) {

        return userService.updateUser(id, dto);
    }

    // POST: Enviar al correo el código para cambiar la contraseña
    @PreAuthorize("#id.toString() == authentication.name")
    @PostMapping("/{id}/password-code")
    public void requestPasswordChange(
            @PathVariable Long id,
            @RequestBody PasswordUpdateDTO dto,
            HttpServletRequest request) {

        accountService.requestPasswordChange(id, dto.getCurrentPassword(), request.getRemoteAddr());
    }

    // PATCH: Actualizar la contraseña, con el código del correo

    @PreAuthorize("#id.toString() == authentication.name")
    @PatchMapping("/{id}/password")
    public Map<String, String> updatePassword(
            @PathVariable Long id,
            @RequestBody PasswordUpdateDTO dto) {

        String token = accountService.changePassword(
                id,
                dto.getCurrentPassword(),
                dto.getNewPassword(),
                dto.getCode()
        );
        return Map.of("token", token);
    }

    // POST: Enviar un código al correo nuevo
    @PreAuthorize("#id.toString() == authentication.name")
    @PostMapping("/{id}/email-code")
    public void requestEmailChange(
            @PathVariable Long id,
            @RequestBody EmailChangeDTO dto,
            HttpServletRequest request) {

        accountService.requestEmailChange(id, dto.currentPassword(), dto.newEmail(), request.getRemoteAddr());
    }

    // PATCH: Cambiar el correo, con el código que ha llegado al nuevo
    @PreAuthorize("#id.toString() == authentication.name")
    @PatchMapping("/{id}/email")
    public Map<String, String> updateEmail(@PathVariable Long id, @RequestBody EmailChangeDTO dto) {
        return Map.of("token", accountService.changeEmail(id, dto.code()));
    }

    // POST: Eliminar la propia cuenta, con la contraseña
    @PreAuthorize("#id.toString() == authentication.name")
    @PostMapping("/{id}/deletion")
    public void deleteOwnAccount(@PathVariable Long id, @RequestBody AccountDeleteDTO dto) {
        accountService.deleteAccount(id, dto.currentPassword());
    }

    // DELETE: Eliminar un usuario sin citas ni negocios. Solo el administrador
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public void deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
    }
}