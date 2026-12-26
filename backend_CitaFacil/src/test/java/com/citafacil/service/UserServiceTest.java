package com.citafacil.service;

import com.citafacil.dto.UserDTO.UserCreateDTO;
import com.citafacil.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Datos obligatorios al registrarse. No necesita base de datos. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, passwordEncoder, null, null, null, null, null);
    }

    private UserCreateDTO newUser(String name, String email, String password) {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setName(name);
        dto.setEmail(email);
        dto.setPassword(password);
        return dto;
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sin-arroba", "a@", "@b.es", "con espacio@b.es"})
    void invalidEmailIsRejected(String email) {
        assertThatThrownBy(() -> userService.saveUser(newUser("Ana", email, "clave-larga")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void nameAndPasswordAreRequired() {
        assertThatThrownBy(() -> userService.saveUser(newUser(" ", "ana@prueba.test", "clave-larga")))
                .hasMessage("El nombre es obligatorio");
        assertThatThrownBy(() -> userService.saveUser(newUser("Ana", "ana@prueba.test", "7letras")))
                .hasMessage("La contraseña debe tener al menos 8 caracteres");
        verify(userRepository, never()).save(any());
    }
}
