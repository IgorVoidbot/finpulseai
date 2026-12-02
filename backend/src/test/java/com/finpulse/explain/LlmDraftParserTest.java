package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LlmDraftParserTest {

    @Test
    void parsesTheThreeBlocks() {
        var d = LlmDraftParser.parse("{\"why\":[\" a \"],\"items\":[\"b\",\"c\"],\"risks\":[\"d\"]}");
        assertThat(d).hasValueSatisfying(x -> {
            assertThat(x.why()).containsExactly("a");
            assertThat(x.items()).containsExactly("b", "c");
            assertThat(x.risks()).containsExactly("d");
        });
    }

    @Test
    void toleratesJsonCodeFence() {
        assertThat(LlmDraftParser.parse("```json\n{\"why\":[\"a\"],\"items\":[\"b\"],\"risks\":[\"c\"]}\n```"))
                .isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "texto livre, não é JSON", "[\"a\"]", "{\"why\":[\"a\"],\"items\":[\"b\"]}",
        "{\"why\":\"a\",\"items\":[\"b\"],\"risks\":[\"c\"]}", "{\"why\":[1],\"items\":[\"b\"],\"risks\":[\"c\"]}",
        "{\"why\":[\"a\"],\"items\":[\"b\"],\"risks\":[\"c\"]", "null"
    })
    void rejectsAnythingElse(String raw) {
        assertThat(LlmDraftParser.parse(raw)).isEmpty();
    }
}
