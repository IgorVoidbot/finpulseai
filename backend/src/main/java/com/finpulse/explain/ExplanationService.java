package com.finpulse.explain;

import com.finpulse.explain.Explanation.Block;
import com.finpulse.explain.LlmClient.LlmCallException;
import com.finpulse.explain.LlmClient.LlmReply;
import com.finpulse.explain.OutputGuardrail.Draft;
import com.finpulse.shared.event.UserDeleted;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Ponto único da camada de explicação (PRD §4.4). O template determinístico é sempre gerado. Quando a reescrita
 * por LLM está ligada e com chave, o fluxo é:
 *
 * <ol>
 *   <li><b>cache</b> pelo hash do plano anônimo: explicação aprovada é devolvida sem chamar o LLM; reescrita
 *       rejeitada há pouco devolve o template sem chamar de novo;</li>
 *   <li><b>disjuntor</b>: depois de timeout/erro de rede/HTTP, vai direto ao template por alguns minutos;</li>
 *   <li><b>cota diária por usuário</b>, descontada só nesse cache miss (em memória: zera no restart e é por
 *       instância);</li>
 *   <li>chamada (timeout curto, sem retries) → JSON → {@link OutputGuardrail};</li>
 *   <li>qualquer falha cai <b>silenciosamente</b> no template, e o motivo vai para o log (sem conteúdo nem PII).</li>
 * </ol>
 *
 * <p>O {@code userId} serve só para a cota. Ele nunca vai para o prompt.
 */
@Service
@EnableConfigurationProperties(LlmExplainerProperties.class)
public class ExplanationService {

    private static final Logger log = LoggerFactory.getLogger(ExplanationService.class);

    /** Resultado com o motivo do fallback (vazio quando veio do LLM ou a reescrita está desligada). */
    public record Outcome(Explanation explanation, Optional<FallbackReason> fallback) {
    }

    private sealed interface CacheEntry permits Approved, Rejected {
    }

    private record Approved(Explanation explanation) implements CacheEntry {
    }

    private record Rejected(FallbackReason reason) implements CacheEntry {
    }

    private record QuotaKey(UUID userId, LocalDate day) {
    }

    private final TemplateExplainer templates = new TemplateExplainer();
    private final LlmExplainerProperties props;
    private final Clock clock;
    private final LlmClient client;
    private final LlmPrompt prompt;
    private final OutputGuardrail guardrail;
    private final Cache<String, CacheEntry> cache;
    private final Cache<QuotaKey, AtomicInteger> quota;
    /** Disjuntor simples: até quando o LLM não deve ser chamado (null = fechado). */
    private volatile java.time.Instant circuitOpenUntil;

    @Autowired
    public ExplanationService(LlmExplainerProperties props, Clock clock) {
        this(props, clock, props.usable() ? new SpringAiLlmClient(props) : null);
        if (props.enabled() && !props.usable()) {
            log.warn("explain llm enabled but AI_API_KEY is empty: using templates only");
        } else if (props.usable()) {
            log.info("explain llm enabled model={} timeoutMs={} dailyQuota={}", props.model(),
                    props.timeout().toMillis(), props.dailyQuota());
        }
    }

    ExplanationService(LlmExplainerProperties props, Clock clock, LlmClient client) {
        this.props = props;
        this.clock = clock;
        this.client = client;
        this.prompt = client == null ? null : new LlmPrompt();
        this.guardrail = new OutputGuardrail(props.maxParagraphsPerBlock(), props.maxBlockChars(),
                props.maxTotalChars());
        this.cache = Caffeine.newBuilder().maximumSize(props.cacheMaxSize())
                .expireAfter(new com.github.benmanes.caffeine.cache.Expiry<String, CacheEntry>() {
                    @Override
                    public long expireAfterCreate(String key, CacheEntry value, long currentTime) {
                        Duration ttl = value instanceof Approved ? props.cacheTtl() : props.rejectionCacheTtl();
                        return ttl.toNanos();
                    }

                    @Override
                    public long expireAfterUpdate(String key, CacheEntry value, long currentTime,
                            long currentDuration) {
                        return expireAfterCreate(key, value, currentTime);
                    }

                    @Override
                    public long expireAfterRead(String key, CacheEntry value, long currentTime,
                            long currentDuration) {
                        return currentDuration;
                    }
                }).build();
        this.quota = Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(48)).maximumSize(100_000).build();
    }

    public Explanation explain(UUID userId, ExplainablePlan plan) {
        return explainWithOutcome(userId, plan).explanation();
    }

    public Outcome explainWithOutcome(UUID userId, ExplainablePlan plan) {
        Explanation template = templates.explain(plan);
        if (client == null) {
            return new Outcome(template, Optional.empty());
        }
        String key = LlmPrompt.cacheKey(props.model(), plan);
        CacheEntry cached = cache.getIfPresent(key);
        if (cached instanceof Approved a) {
            log.debug("explain source=LLM cache=hit");
            return new Outcome(a.explanation(), Optional.empty());
        }
        if (cached instanceof Rejected) {
            return fallback(template, FallbackReason.CACHED_REJECTION, -1);
        }
        java.time.Instant openUntil = circuitOpenUntil;
        if (openUntil != null && clock.instant().isBefore(openUntil)) {
            return fallback(template, FallbackReason.CIRCUIT_OPEN, -1);
        }
        if (!tryAcquire(userId)) {
            return fallback(template, FallbackReason.QUOTA_EXCEEDED, -1);
        }

        long start = System.nanoTime();
        LlmReply reply;
        try {
            reply = client.complete(prompt.system(), prompt.user(plan, template));
        } catch (LlmCallException e) {
            if (e.reason() == FallbackReason.TIMEOUT || e.reason() == FallbackReason.NETWORK_ERROR
                    || e.reason() == FallbackReason.HTTP_ERROR) {
                circuitOpenUntil = clock.instant().plus(props.circuitOpenDuration());
            }
            return fallback(template, e.reason(), elapsedMs(start));
        } catch (RuntimeException e) {
            // Só a classe: a mensagem pode conter trechos da resposta.
            log.warn("explain unexpected error type={}", e.getClass().getSimpleName());
            return fallback(template, FallbackReason.UNEXPECTED_ERROR, elapsedMs(start));
        }
        circuitOpenUntil = null;
        long ms = elapsedMs(start);

        if (reply.finishReason() != null && reply.finishReason().equalsIgnoreCase("length")) {
            return reject(key, template, FallbackReason.TRUNCATED, ms);
        }
        Optional<Draft> draft = LlmDraftParser.parse(reply.text());
        if (draft.isEmpty()) {
            return reject(key, template, FallbackReason.INVALID_JSON, ms);
        }
        Optional<FallbackReason> verdict = guardrail.check(plan, template, draft.get());
        if (verdict.isPresent()) {
            return reject(key, template, verdict.get(), ms);
        }

        Explanation rewritten = withTemplateTitles(template, draft.get());
        cache.put(key, new Approved(rewritten));
        log.info("explain source=LLM latencyMs={}", ms);
        return new Outcome(rewritten, Optional.empty());
    }

    /** Os títulos dos blocos são fixos (do template); o LLM só reescreve os parágrafos. */
    private static Explanation withTemplateTitles(Explanation template, Draft d) {
        List<List<String>> paragraphs = List.of(d.why(), d.items(), d.risks());
        List<Block> blocks = new java.util.ArrayList<>();
        for (int i = 0; i < template.blocks().size(); i++) {
            Block t = template.blocks().get(i);
            blocks.add(new Block(t.kind(), t.title(), paragraphs.get(i)));
        }
        return new Explanation(blocks, Explanation.Source.LLM);
    }

    /** Exclusão do usuário (LGPD): apaga a cota dele. O cache de explicações é anônimo (hash do plano) e fica. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onUserDeleted(UserDeleted event) {
        quota.asMap().keySet().removeIf(k -> k.userId().equals(event.userId()));
    }

    /** Só para testes: cota já usada hoje pelo usuário. */
    int quotaUsedToday(UUID userId) {
        AtomicInteger used = quota.getIfPresent(new QuotaKey(userId, LocalDate.now(clock)));
        return used == null ? 0 : used.get();
    }

    private boolean tryAcquire(UUID userId) {
        AtomicInteger used = quota.get(new QuotaKey(userId, LocalDate.now(clock)), k -> new AtomicInteger());
        if (used.incrementAndGet() > props.dailyQuota()) {
            used.decrementAndGet();
            return false;
        }
        return true;
    }

    /** Rejeição da resposta (formato ou guardrail): guarda no cache curto para não gastar cota de novo. */
    private Outcome reject(String key, Explanation template, FallbackReason reason, long ms) {
        cache.put(key, new Rejected(reason));
        return fallback(template, reason, ms);
    }

    private static Outcome fallback(Explanation template, FallbackReason reason, long ms) {
        if (reason == FallbackReason.QUOTA_EXCEEDED || reason == FallbackReason.CACHED_REJECTION
                || reason == FallbackReason.CIRCUIT_OPEN) {
            log.info("explain source=TEMPLATE fallback={}", reason);
        } else {
            log.warn("explain source=TEMPLATE fallback={} latencyMs={}", reason, ms);
        }
        return new Outcome(template, Optional.of(reason));
    }

    private static long elapsedMs(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
