package com.finpulse.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTOs de autenticação. O {@code toString()} oculta e-mail, senha e token (nunca podem ir para um log). */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 254) String email,
            @NotBlank(message = "informe a senha")
            @Size(min = 8, max = 72, message = "a senha deve ter entre 8 e 72 caracteres") String password) {

        @Override
        public String toString() {
            return "RegisterRequest[email=<oculto>, password=<oculto>]";
        }
    }

    public record LoginRequest(
            @NotBlank(message = "informe o e-mail") String email,
            @NotBlank(message = "informe a senha") String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=<oculto>, password=<oculto>]";
        }
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

        @Override
        public String toString() {
            return "TokenResponse[accessToken=<oculto>, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
        }
    }
}
