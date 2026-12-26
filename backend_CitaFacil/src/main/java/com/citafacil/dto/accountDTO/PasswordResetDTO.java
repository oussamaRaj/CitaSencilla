package com.citafacil.dto.accountDTO;

public record PasswordResetDTO(String email, String code, String newPassword) {
}
