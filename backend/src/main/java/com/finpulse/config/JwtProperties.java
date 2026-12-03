package com.finpulse.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuração do JWT. A aplicação não sobe com segredo ausente ou curto (HS256 exige ≥ 256 bits). */
@Validated
@ConfigurationProperties(prefix = "finpulse.jwt")
public record JwtProperties(
        @NotBlank(message = "defina JWT_SECRET (gere com: openssl rand -base64 48)") String secret,
        @Min(1) long ttlMinutes,
        @NotBlank String issuer) {

    public static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret != null && !secret.isBlank()
                && secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET precisa ter pelo menos " + MIN_SECRET_BYTES + " bytes");
        }
    }

    @Override
    public String toString() {
        // Nunca expõe o segredo (ex.: em mensagens de erro de binding ou logs de configuração).
        return "JwtProperties[secret=<oculto>, ttlMinutes=" + ttlMinutes + ", issuer=" + issuer + "]";
    }

    public byte[] secretBytes() {
        return secret.getBytes(StandardCharsets.UTF_8);
    }
}
