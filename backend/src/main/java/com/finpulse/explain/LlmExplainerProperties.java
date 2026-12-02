package com.finpulse.explain;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Reescrita opcional da explicação por LLM (PRD §4.4, S5-02). Desligada por padrão.
 *
 * @param enabled              liga a reescrita ({@code APP_AI_EXPLAINER_ENABLED}, padrão false)
 * @param baseUrl              API OpenAI-compatible ({@code AI_BASE_URL}, padrão DeepSeek)
 * @param apiKey               chave ({@code AI_API_KEY}); vazia = reescrita desligada, mesmo com enabled=true
 * @param model                modelo ({@code AI_MODEL}, padrão deepseek-chat)
 * @param temperature          baixa de propósito (0,2): reescrever, não criar
 * @param maxTokens            teto de tokens da resposta
 * @param timeout              tempo máximo da chamada (sem retries)
 * @param dailyQuota           chamadas por usuário por dia (só cache miss conta)
 * @param cacheTtl             validade de uma explicação aprovada no cache (chave = hash do plano anônimo)
 * @param rejectionCacheTtl    por quanto tempo um plano cuja reescrita foi rejeitada não chama o LLM de novo
 * @param maxParagraphsPerBlock limite de parágrafos por bloco na resposta
 * @param maxBlockChars        limite de caracteres por bloco
 * @param maxTotalChars        limite de caracteres da resposta inteira
 * @param circuitOpenDuration  após TIMEOUT, NETWORK_ERROR ou HTTP_ERROR, tempo em que o LLM não é chamado
 */
@ConfigurationProperties(prefix = "finpulse.explain.llm")
public record LlmExplainerProperties(boolean enabled, String baseUrl, String apiKey, String model,
        Double temperature, Integer maxTokens, Duration timeout, Integer dailyQuota, Duration cacheTtl,
        Long cacheMaxSize, Duration rejectionCacheTtl, Integer maxParagraphsPerBlock, Integer maxBlockChars,
        Integer maxTotalChars, Duration circuitOpenDuration) {

    public LlmExplainerProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.deepseek.com" : baseUrl.strip();
        apiKey = apiKey == null ? "" : apiKey.strip();
        model = model == null || model.isBlank() ? "deepseek-chat" : model.strip();
        temperature = temperature == null ? 0.2 : temperature;
        maxTokens = maxTokens == null ? 450 : maxTokens;
        timeout = timeout == null ? Duration.ofSeconds(6) : timeout;
        dailyQuota = dailyQuota == null ? 10 : dailyQuota;
        cacheTtl = cacheTtl == null ? Duration.ofHours(24) : cacheTtl;
        cacheMaxSize = cacheMaxSize == null ? 10_000L : cacheMaxSize;
        rejectionCacheTtl = rejectionCacheTtl == null ? Duration.ofHours(1) : rejectionCacheTtl;
        maxParagraphsPerBlock = maxParagraphsPerBlock == null ? 6 : maxParagraphsPerBlock;
        maxBlockChars = maxBlockChars == null ? 1000 : maxBlockChars;
        maxTotalChars = maxTotalChars == null ? 2400 : maxTotalChars;
        circuitOpenDuration = circuitOpenDuration == null ? Duration.ofMinutes(2) : circuitOpenDuration;
        if (temperature < 0 || temperature > 0.2) {
            throw new IllegalArgumentException("finpulse.explain.llm.temperature deve estar entre 0 e 0,2");
        }
    }

    /** Ligado e com chave: só assim o LLM é chamado. */
    public boolean usable() {
        return enabled && !apiKey.isEmpty();
    }

    /** Valores padrão (reescrita desligada). */
    public static LlmExplainerProperties disabled() {
        return new LlmExplainerProperties(false, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    @Override
    public String toString() {
        // Nunca expõe a chave (ex.: em logs de configuração ou mensagens de erro).
        return "LlmExplainerProperties[enabled=" + enabled + ", baseUrl=" + baseUrl + ", model=" + model
                + ", apiKey=" + (apiKey.isEmpty() ? "<vazia>" : "<definida>") + "]";
    }
}
