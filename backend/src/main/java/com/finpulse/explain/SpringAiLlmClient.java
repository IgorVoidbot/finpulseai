package com.finpulse.explain;

import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

/**
 * Cliente OpenAI-compatible (DeepSeek por padrão) via Spring AI. Base URL e chave sempre explícitas: o SDK só lê
 * {@code OPENAI_*} do ambiente quando elas faltam, o que aqui nunca acontece. {@code maxRetries=0}, timeout curto e
 * resposta em {@code json_object}.
 */
public final class SpringAiLlmClient implements LlmClient {

    private final OpenAiChatModel model;

    public SpringAiLlmClient(LlmExplainerProperties p) {
        if (p.apiKey().isEmpty()) {
            throw new IllegalArgumentException("AI_API_KEY vazia");
        }
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(p.baseUrl())
                .apiKey(p.apiKey())
                .model(p.model())
                .temperature(p.temperature())
                .maxTokens(p.maxTokens())
                .timeout(p.timeout())
                .maxRetries(0)
                .responseFormat(OpenAiChatModel.ResponseFormat.builder()
                        .type(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT).build())
                .build();
        this.model = OpenAiChatModel.builder().options(options).build();
    }

    @Override
    public LlmReply complete(String systemPrompt, String userPrompt) {
        ChatResponse response;
        try {
            response = model.call(new Prompt(List.of(new SystemMessage(systemPrompt), new UserMessage(userPrompt))));
        } catch (RuntimeException e) {
            throw new LlmCallException(classify(e), e);
        }
        Generation g = response == null ? null : response.getResult();
        if (g == null || g.getOutput() == null) {
            throw new LlmCallException(FallbackReason.INVALID_JSON, null);
        }
        String finish = g.getMetadata() == null ? null : g.getMetadata().getFinishReason();
        return new LlmReply(g.getOutput().getText(), finish);
    }

    /** Classifica pela cadeia de causas, sem depender da mensagem (que pode conter trechos da resposta). */
    static FallbackReason classify(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InterruptedIOException || t instanceof TimeoutException
                    || t.getClass().getSimpleName().contains("Timeout")) {
                return FallbackReason.TIMEOUT;
            }
        }
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof com.openai.errors.OpenAIServiceException) {
                return FallbackReason.HTTP_ERROR;
            }
            if (t instanceof com.openai.errors.OpenAIIoException || t instanceof java.io.IOException) {
                return FallbackReason.NETWORK_ERROR;
            }
        }
        return FallbackReason.UNEXPECTED_ERROR;
    }
}
