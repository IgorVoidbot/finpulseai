package com.finpulse.explain;

import com.finpulse.explain.OutputGuardrail.Draft;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lê a resposta JSON do LLM: {@code {"why": [...], "items": [...], "risks": [...]}}. Qualquer desvio de formato
 * (não é JSON, falta bloco, bloco que não é lista de strings) vira {@link Optional#empty()} → INVALID_JSON.
 * Tolera só uma cerca de código ```json em volta, que alguns modelos acrescentam.
 */
final class LlmDraftParser {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private LlmDraftParser() {
    }

    static Optional<Draft> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String s = raw.strip();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        try {
            JsonNode root = JSON.readTree(s);
            if (root == null || !root.isObject()) {
                return Optional.empty();
            }
            List<String> why = strings(root.get("why"));
            List<String> items = strings(root.get("items"));
            List<String> risks = strings(root.get("risks"));
            if (why == null || items == null || risks == null) {
                return Optional.empty();
            }
            return Optional.of(new Draft(why, items, risks));
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }

    private static List<String> strings(JsonNode node) {
        if (node == null || !node.isArray()) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (JsonNode n : node) {
            if (!n.isString()) {
                return null;
            }
            out.add(n.asString().strip());
        }
        return out;
    }
}
