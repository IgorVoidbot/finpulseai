package com.finpulse.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 254) String email,
            @NotBlank(message = "informe a senha")
            @Size(min = 8, max = 72, message = "a senha deve ter entre 8 e 72 caracteres") String password) {
    }

    public record LoginRequest(
            @NotBlank(message = "informe o e-mail") String email,
            @NotBlank(message = "informe a senha") String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }
}
