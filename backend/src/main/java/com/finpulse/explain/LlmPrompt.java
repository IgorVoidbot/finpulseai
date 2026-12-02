package com.finpulse.explain;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prompts da reescrita. O system prompt é fixo (arquivo de recursos), e por isso a DeepSeek consegue reaproveitar o
 * cache de contexto. O user prompt leva só o {@link ExplainablePlan} anônimo e o texto-base do template para o
 * mesmo plano (PRD §4.4): nada de id, nome, e-mail ou descrição de transação.
 */
public final class LlmPrompt {

    /** Mude ao alterar o system prompt ou o formato: invalida o cache de explicações aprovadas. */
    static final String VERSION = "v1";
    static final String SYSTEM_RESOURCE = "explain/llm_system_prompt.txt";

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
            .build();

    private final String system;

    public LlmPrompt() {
        try (InputStream in = LlmPrompt.class.getClassLoader().getResourceAsStream(SYSTEM_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("System prompt não encontrado: " + SYSTEM_RESOURCE);
            }
            this.system = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String system() {
        return system;
    }

    public String user(ExplainablePlan plan, Explanation template) {
        Map<String, Object> base = new LinkedHashMap<>();
        base.put("why", paragraphs(template, Explanation.BlockKind.WHY));
        base.put("items", paragraphs(template, Explanation.BlockKind.ITEMS));
        base.put("risks", paragraphs(template, Explanation.BlockKind.RISKS));
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("plano", plan);
        root.put("textoBase", base);
        return JSON.writeValueAsString(root);
    }

    /** Chave do cache: SHA-256 de versão do prompt + modelo + plano anônimo serializado. */
    public static String cacheKey(String model, ExplainablePlan plan) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update((VERSION + "|" + model + "|").getBytes(StandardCharsets.UTF_8));
            sha.update(JSON.writeValueAsBytes(plan));
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> paragraphs(Explanation e, Explanation.BlockKind kind) {
        return e.blocks().stream().filter(b -> b.kind() == kind).findFirst()
                .map(Explanation.Block::paragraphs).orElse(List.of());
    }
}
