package com.finpulse.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.market.MarketProperties;
import com.finpulse.user.AuthDtos.LoginRequest;
import com.finpulse.user.AuthDtos.RegisterRequest;
import com.finpulse.user.AuthDtos.TokenResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Records geram toString() com todos os campos: os que carregam credenciais precisam ocultá-las. */
class SecretsToStringTest {

    @Test
    void authDtosHideEmailPasswordAndToken() {
        assertThat(new RegisterRequest("fulano@privado.dev", "senha-secreta-1").toString())
                .doesNotContain("fulano", "senha-secreta");
        assertThat(new LoginRequest("fulano@privado.dev", "senha-secreta-1").toString())
                .doesNotContain("fulano", "senha-secreta");
        assertThat(new TokenResponse("eyJ.token.assinatura", "Bearer", 3600).toString())
                .doesNotContain("eyJ", "assinatura").contains("3600");
    }

    @Test
    void configurationRecordsHideSecrets() {
        String secret = "segredo-jwt-0123456789-abcdefghij-XYZ";
        assertThat(new JwtProperties(secret, 60, "finpulse").toString()).doesNotContain(secret).contains("finpulse");
        var brapi = new MarketProperties.Brapi("https://brapi.dev", "token-brapi-secreto", 10, 3,
                Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofSeconds(5), Duration.ofMinutes(15));
        assertThat(brapi.toString()).doesNotContain("token-brapi-secreto").contains("<definido>");
    }
}
