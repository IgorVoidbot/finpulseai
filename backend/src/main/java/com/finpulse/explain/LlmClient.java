package com.finpulse.explain;

/** Chamada de chat a um LLM. Implementações não fazem retry e lançam {@link LlmCallException} com o motivo. */
public interface LlmClient {

    LlmReply complete(String systemPrompt, String userPrompt);

    /** Texto devolvido e o motivo de parada informado pela API (ex.: "stop", "length"), se houver. */
    record LlmReply(String text, String finishReason) {
    }

    /** Falha na chamada, já classificada. A mensagem nunca carrega o prompt nem a resposta. */
    final class LlmCallException extends RuntimeException {
        private final FallbackReason reason;

        public LlmCallException(FallbackReason reason, Throwable cause) {
            super(reason.name(), cause);
            this.reason = reason;
        }

        public FallbackReason reason() {
            return reason;
        }
    }
}
