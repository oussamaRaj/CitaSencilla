package com.citafacil.dto.accountDTO;

// Primero llegan la contraseña y el correo nuevo; después, solo el código
public record EmailChangeDTO(String currentPassword, String newEmail, String code) {
}
