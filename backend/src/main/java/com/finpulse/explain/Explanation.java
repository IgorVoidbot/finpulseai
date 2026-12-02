package com.finpulse.explain;

import java.util.List;

/**
 * Explicação do plano em três blocos fixos, sempre nesta ordem: {@link BlockKind#WHY}, {@link BlockKind#ITEMS} e
 * {@link BlockKind#RISKS} (PRD §4.4). O aviso educacional não faz parte da explicação: ele vem fixo em
 * {@code PlanResponse.disclaimer}, então nenhuma reescrita consegue removê-lo.
 */
public record Explanation(List<Block> blocks, Source source) {

    public Explanation {
        blocks = List.copyOf(blocks);
    }

    public record Block(BlockKind kind, String title, List<String> paragraphs) {
        public Block {
            paragraphs = List.copyOf(paragraphs);
        }
    }

    public enum BlockKind {
        /** Por que este plano? */
        WHY,
        /** O que cada item faz na prática? */
        ITEMS,
        /** Riscos e liquidez. */
        RISKS
    }

    /** De onde veio o texto: template determinístico ou reescrita por LLM aprovada pelo guardrail. */
    public enum Source {
        TEMPLATE,
        LLM
    }
}
