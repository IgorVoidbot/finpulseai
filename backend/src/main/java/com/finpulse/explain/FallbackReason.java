package com.finpulse.explain;

/** Por que a explicação ficou no template em vez da reescrita do LLM. Vai para o log (sem conteúdo nem PII). */
public enum FallbackReason {
    /** Chave de cache: a reescrita deste mesmo plano já tinha sido rejeitada há pouco. */
    CACHED_REJECTION,
    QUOTA_EXCEEDED,
    /** Disjuntor aberto: a API falhou há pouco (timeout/rede/HTTP), então nem tenta. */
    CIRCUIT_OPEN,
    TIMEOUT,
    /** A API respondeu com erro HTTP (4xx/5xx). */
    HTTP_ERROR,
    /** Falha de rede/conexão antes de haver resposta. */
    NETWORK_ERROR,
    /** Resposta cortada pelo limite de tokens. */
    TRUNCATED,
    INVALID_JSON,
    /** Algum bloco veio vazio. */
    GUARDRAIL_EMPTY,
    /** Bloco ou resposta longos demais. */
    GUARDRAIL_LENGTH,
    GUARDRAIL_NUMBER,
    GUARDRAIL_TICKER,
    GUARDRAIL_PHRASE,
    UNEXPECTED_ERROR
}
