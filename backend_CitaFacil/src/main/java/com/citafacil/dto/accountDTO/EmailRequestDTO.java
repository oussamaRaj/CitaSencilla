package com.citafacil.dto.accountDTO;

// La contraseña solo hace falta para pedir otro código de registro
public record EmailRequestDTO(String email, String password) {
}
