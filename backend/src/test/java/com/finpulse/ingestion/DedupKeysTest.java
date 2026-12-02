package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DedupKeysTest {

    private static ParsedStatement.Line line(String date, String amount, String desc, String fitId) {
        return new ParsedStatement.Line(LocalDate.parse(date), new BigDecimal(amount), desc, fitId, 1);
    }

    @Test
    void identicalPurchasesOnSameDayGetDistinctKeys() {
        var coffee = line("2026-03-02", "-6.50", "CAFE DA ESQUINA", null);
        List<String> keys = DedupKeys.generate(List.of(coffee, coffee));
        assertThat(keys).doesNotHaveDuplicates().allMatch(k -> k.startsWith("HASH:"));
    }

    @Test
    void reimportingSameLinesProducesSameKeys() {
        var lines = List.of(line("2026-03-02", "-6.50", "Café da Esquina", null),
                line("2026-03-02", "-6.50", "CAFE DA ESQUINA", null),
                line("2026-03-03", "-10.00", "UBER", null));
        assertThat(DedupKeys.generate(lines)).isEqualTo(DedupKeys.generate(List.copyOf(lines)));
    }

    @Test
    void accentsAndSpacingDoNotChangeTheKey() {
        var a = DedupKeys.generate(List.of(line("2026-03-02", "-6.50", "Café  da Esquina", null)));
        var b = DedupKeys.generate(List.of(line("2026-03-02", "-6.50", "CAFE DA ESQUINA", null)));
        assertThat(a).isEqualTo(b);
    }

    @Test
    void usesBankIdWhenPresent() {
        assertThat(DedupKeys.generate(List.of(line("2026-03-02", "-1.00", "X", "FIT-9"))))
                .containsExactly("OFX:FIT-9");
        String longId = "x".repeat(400);
        assertThat(DedupKeys.generate(List.of(line("2026-03-02", "-1.00", "X", longId))).getFirst())
                .hasSizeLessThanOrEqualTo(300);
    }
}
